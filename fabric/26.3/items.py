"""Item context, block entity components, crafting and tooltip migration."""
import re
FAB = 'com.abovethememe.fabric.'
def translate(name,s,calls):
    if name in {"PlayerUniversalTraitHandler", "JsonTraitPaperItem", "ConceptItemGrafting"}:
        s = s.replace('"minecraft:generic.', '"minecraft:')
    if name == "Port":
        s = s.replace("inst.save()", "MobEffectInstance.CODEC.encodeStart(registries().createSerializationContext(NbtOps.INSTANCE),inst).getOrThrow()")
        s = s.replace("return e.saveWithId(registries());", """var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING,registries());
        e.saveWithId(out);
        return out.buildResult();""")
        s = s.replace("e.saveToItem(item,registries());", """var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING,registries());
        e.saveCustomOnly(out);
        e.removeComponentsFromTag(out);
        net.minecraft.world.item.BlockItem.setBlockEntityData(item,e.getType(),out);
        item.applyComponents(e.collectComponents());""")
        s = s.replace("component.predicates.DataComponentPredicate.allOf", "component.DataComponentExactPredicate.allOf")
        s = s.replace("stack.getItemHolder()", "stack.typeHolder()")
        s = s.replace('ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION','InteractionResult.TRY_WITH_EMPTY_HAND')
        s = s.replace('return result.result();','return result;')
    if name == 'StackData':
        s = s.replace('return data == null ? getTagElement(stack,"BlockEntityTag") : data.copyTag();','''if (data == null) return getTagElement(stack,"BlockEntityTag");
        var tag=data.copyTagWithoutId();
        tag.putString("id",BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(data.type()).toString());
        return tag;''')
        s = s.replace('return stack.get(DataComponents.BLOCK_ENTITY_DATA).getUnsafe();', '''var component=stack.get(DataComponents.BLOCK_ENTITY_DATA);
            return component!=null ? component.getUnsafe() : getTagElement(stack,name);''')
        s = s.replace("CustomData.set(DataComponents.BLOCK_ENTITY_DATA,stack,tag);",'''var id=net.minecraft.resources.Identifier.tryParse(tag.getStringOr("id",""));
            var type=id==null ? null : BuiltInRegistries.BLOCK_ENTITY_TYPE.getValue(id);
            if (type==null) {
                getOrCreateTag(stack).put(name,tag);
            } else {
                tag.remove("id");
                stack.set(DataComponents.BLOCK_ENTITY_DATA,net.minecraft.world.item.component.TypedEntityData.of(type,tag));
            }''')
        s = s.replace('stack.saveOptional(Port.registries())','ItemStack.OPTIONAL_CODEC.encodeStart(Port.registries().createSerializationContext(NbtOps.INSTANCE),stack).getOrThrow()')
        s = s.replace('ItemStack.parseOptional(Port.registries(),tag)','ItemStack.OPTIONAL_CODEC.parse(Port.registries().createSerializationContext(NbtOps.INSTANCE),tag).result().orElse(ItemStack.EMPTY)')
        s = s.replace('.getDataVersion().getVersion()', '.dataVersion().version()').replace('.MOB_EFFECT.getHolder(id)', '.MOB_EFFECT.get(id)')
    if name == 'PotionUtils':
        s = s.replace('new Potion()', 'new Potion("empty")').replace('.forEachEffect(effects::add)', '.forEachEffect(effects::add,1.0F)')
    if 'new PotionContents(' in s or 'new net.minecraft.world.item.alchemy.PotionContents(' in s:
        s = calls(s,re.compile(r'new (?:net.minecraft.world.item.alchemy.)?PotionContents\('),
                  lambda m,a:m[0]+', '.join(a+['old.customName()' if name=='PotionUtils' else 'java.util.Optional.empty()'])+')' if len(a)==3 else None)
    if name == "TraitParts":
        s = s.replace('BlockItem.setBlockEntityData(copy,be.getType(),payload);',"""var output=net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING,com.abovethememe.port.Port.registries());
            com.abovethememe.fabric.StorageIO.fields(output,payload);
            BlockItem.setBlockEntityData(copy,be.getType(),output);""")
    # Keep the existing list-based tooltip builders. This preserves early returns,
    # indented fragments, local player conditions and delegated description logic.
    if "void appendHoverText(" in s:
        def hover(m):
            args=m[1].split(',')
            if len(args)!=4: return m[0]
            vs=[q.strip().split()[-1] for q in args]
            return ('public void appendHoverText('+args[0]+', '+args[1].strip()+', net.minecraft.world.item.component.TooltipDisplay display, '
                    'java.util.function.Consumer<net.minecraft.network.chat.Component> sink, '+args[3].strip()+') {\n'
                    '        var text = new java.util.ArrayList<net.minecraft.network.chat.Component>();\n'
                    '        oob$tooltip('+vs[0]+', '+vs[1]+', text, '+vs[3]+');\n'
                    '        text.forEach(sink);\n    }\n    private void oob$tooltip('+m[1]+') {')
        s = re.sub(r'public void appendHoverText\(([^)]+)\)\s*\{',hover,s)
    if "void inventoryTick(" in s:
        def tick(m):
            args=m[1].split(',')
            if len(args)!=5: return m[0]
            stack,level,entity,slot,selected=[q.strip().split()[-1] for q in args]
            return ('public void inventoryTick('+args[0]+', net.minecraft.server.level.ServerLevel world, '+args[2].strip()+', '
                    'net.minecraft.world.entity.EquipmentSlot equipped) {\n'
                    '        int index = equipped==null ? -1 : equipped.getIndex();\n'
                    '        if ('+entity+' instanceof net.minecraft.world.entity.player.Player ownerPlayer) {\n'
                    '            var inventory = ownerPlayer.getInventory();\n'
                    '            for (int i=0; i<inventory.getContainerSize(); i++) if (inventory.getItem(i)=='+stack+') { index=i; break; }\n'
                    '        }\n'
                    '        oob$tick('+stack+',world,'+entity+',index,equipped==net.minecraft.world.entity.EquipmentSlot.MAINHAND);\n'
                    '    }\n    private void oob$tick('+m[1]+') {')
        s = re.sub(r'public void inventoryTick\(([^)]+)\)\s*\{', tick,s)
    if name in ("CameraItem","ConceptKnifeItem"):
        s = re.sub(r'public void releaseUsing\(([^)]+)\)\s*\{',lambda m: 'public boolean releaseUsing('+m[1]+') {\n'
                   '        oob$release('+', '.join(q.split()[-1] for q in m[1].split(','))+');\n'
                   '        return true;\n    }\n    private void oob$release('+m[1]+') {',s)
    if name in ('AuthorBrushNetworkHelper','WorldCodexNetworkHelper'):
        s = re.sub(r'\.isSingleplayerOwner\((\w+\.getGameProfile\(\))\)',r'.isSingleplayerOwner(new net.minecraft.server.players.NameAndId(\1))',s)
    s = re.sub(r'(\b(?:outItem|source|item|ModItems\.\w+\.get\(\)))\.getDescription\(\)',r'\1.getDefaultInstance().getHoverName()',s)
    return s
