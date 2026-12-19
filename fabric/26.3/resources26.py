"""Translate the mod's existing world and client resources for the 26.3 codecs."""
import json
import math
from pathlib import Path

ASSETS = Path("assets/abovethememe")
DOMAIN = "abovethememe:"


def ingredient(value):
    if isinstance(value, list):
        return [ingredient(i) for i in value]
    if isinstance(value, dict):
        if set(value) == {"item"}:
            return value["item"]
        if set(value) == {"tag"}:
            return "#" + value["tag"]
        raise ValueError(f"Unexpected ingredient {value!r}")
    return value


def recipe(d):
    if "ingredient" in d:
        d["ingredient"] = ingredient(d["ingredient"])
    if "ingredients" in d:
        d["ingredients"] = ingredient(d["ingredients"])
    if "key" in d:
        d["key"] = {k: ingredient(v) for k, v in d["key"].items()}
    return d


def dimension_type(d):
    fixed = d.pop("fixed_time", None)
    bed = d.pop("bed_works")
    attrs = {
        "minecraft:gameplay/water_evaporates": d.pop("ultrawarm"),
        "minecraft:gameplay/can_start_raid": d.pop("has_raids"),
        "minecraft:gameplay/piglins_zombify": not d.pop("piglin_safe"),
        "minecraft:gameplay/respawn_anchor_works": d.pop("respawn_anchor_works"),
        "minecraft:gameplay/bed_rule": (
            {"can_set_spawn": "always", "can_sleep": "when_dark",
             "error_message": {"translate": "block.minecraft.bed.no_sleep"}} if bed
            else {"can_set_spawn": "never", "can_sleep": "never", "destroy_on_use": True}
        ),
    }
    if not bed:
        attrs["minecraft:gameplay/straw_bed_rule"] = attrs["minecraft:gameplay/bed_rule"]
    d.pop("effects")
    d.pop("natural")
    d["has_ender_dragon_fight"] = False
    d["has_fixed_time"] = fixed is not None
    d["attributes"] = attrs
    d["default_clock"] = "minecraft:overworld"
    if fixed is not None:
        # Translate the original fixed celestial time into static sky attributes.
        phase = (fixed / 24000.0 - 0.25) % 1.0
        angle = (phase * 2 + 0.5 - math.cos(phase * math.pi) / 2) / 3
        sky = max(0.0, min(1.0, math.cos(2 * math.pi * angle) * 2 + 0.5))
        for body in ("sun", "moon", "star"):
            attrs["minecraft:visual/" + body + "_angle"] = round(angle * 360, 4)
        attrs["minecraft:visual/star_brightness"] = 0.5 * (1.0 - sky) ** 2
        attrs["minecraft:visual/sky_light_factor"] = 0.2 + 0.8 * sky
        attrs["minecraft:gameplay/sky_light_level"] = 4.0 + 11.0 * sky
    return d


def biome(d):
    d["carvers"] = [c for group in d["carvers"].values() for c in group]
    colors = d.pop("effects")
    d["effects"] = {"water_color": f"#{colors.pop('water_color'):06x}"}
    d["attributes"] = {"minecraft:visual/" + k: f"#{v:06x}" for k, v in colors.items()}
    return d


def item_model(name, model):
    key = DOMAIN + "item/" + name
    definition = {"type": "minecraft:model", "model": key}
    if model.get("parent") == "minecraft:builtin/entity":
        model.pop("parent")
        special = {"film_item": "film", "mined_entity_block": "mined"}[name]
        model["textures"] = {"particle": DOMAIN + "item/" +
                             ("living_photo" if special == "film" else "json_trait_paper")}
        definition = {"type": "minecraft:special", "base": key, "model": {"type": DOMAIN + special}}
    if model.get("parent") == "minecraft:item/template_spawn_egg":
        # The generic two-layer template is gone. Use an existing dark egg as a base.
        model["parent"] = "minecraft:item/generated"
        model["textures"] = {"layer0": "minecraft:item/enderman_spawn_egg"}
    if "overrides" in model:
        for override in model.pop("overrides"):
            prop, = override["predicate"]
            if prop != DOMAIN + "entangled":
                raise ValueError("Unknown item property: " + prop)
            definition = {"type": "minecraft:condition", "property": prop, "on_false": definition,
                          "on_true": {"type": "minecraft:model", "model": override["model"]}}
    return {"model": definition}


def grade_filter(d):
    values = {u["name"]: u["values"] for u in d["passes"][0]["uniforms"]}
    color = values["ColorScale"] + values["Saturation"]
    def screen_pass(src, dst, fragment, block, name, uniform):
        return {"vertex_shader": "minecraft:core/screenquad", "fragment_shader": fragment,
                "inputs": [{"sampler_name": "In", "target": src}], "output": dst,
                "uniforms": {block: [{"name": name, "type": "vec4", "value": uniform}]}}
    return {"targets": {"swap": {}}, "passes": [
        screen_pass("minecraft:main", "swap", DOMAIN + "post/bitter", "Grade", "Color", color),
        screen_pass("swap", "minecraft:main", "minecraft:post/blit", "BlitConfig", "ColorModulate", [1.0]*4)
    ]}


def generate(port):
    out = port.OUT / "resources"
    def write(name, data):
        port.write(out / name, json.dumps(data, ensure_ascii=False, indent=2) + "\n")
    def load(p):
        return json.loads(port.read(p))

    write("pack.mcmeta", {"pack": {"min_format": [97, 1], "max_format": [121, 0],
                                  "description": "模因之上 / Above the Meme"}})
    base = port.ROOT / "neoforge/src/main/resources"
    for p in sorted((base / "data").rglob("*.json")):
        path = p.relative_to(base)
        if p.parent.name == "recipe":
            write(path, recipe(load(p)))
        elif p.parent.name == "configured_feature":
            raw = load(p)
            write(path.parent.parent / "feature" / path.name, {"type": raw["type"], **raw.get("config", {})})
        elif p.parent.name == "dimension_type":
            write(path, dimension_type(load(p)))
        elif p.parent.name == "biome" and p.parent.parent.name == "worldgen" and "tags" not in path.parts:
            write(path, biome(load(p)))

    assets = port.ROOT / "src/main/resources" / ASSETS
    for p in sorted((assets / "models/item").glob("*.json")):
        data = load(p)
        definition = item_model(p.stem, data)
        write(ASSETS / "models/item" / p.name, data)
        if p.stem != "quantum_egg_pair":
            write(ASSETS / "items" / p.name, definition)
    for p in sorted((assets / "shaders/post").glob("bitter_*.json")):
        write(ASSETS / "post_effect" / p.name, grade_filter(load(p)))
