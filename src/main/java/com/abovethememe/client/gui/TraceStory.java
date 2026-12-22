package com.abovethememe.client.gui;

import com.abovethememe.core.authorbrush.BrushTraces.Mark;
import com.abovethememe.core.authorbrush.RealityLogEntry;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/** Only facts captured at the event are used. The reader's language supplies vanilla and modded names. */
final class TraceStory {
    private TraceStory() {}

    static String localized(String key) {
        if(key==null || key.isBlank()) return "";
        if(!(key.startsWith("entity.") || key.startsWith("effect.") || key.startsWith("block.") || key.startsWith("item.")))
            return key;
        String result=Component.translatable(key).getString();
        if(result.equals(key) && key.startsWith("item.")) {
            String block="block."+key.substring(5);
            result=Component.translatable(block).getString();
            if(result.equals(block)) result=key;
        }
        return result.equals(key)?key.substring(key.lastIndexOf('.')+1).replace('_',' '):result;
    }

    static String name(String kind,String id) {
        return id.contains(":") ? localized(kind+"."+id.replace(':','.').replace('/','.')) : localized(id);
    }

    static String explosion(String source,String owner,String material,int count) {
        if (count==0) return (owner.isBlank()?"":owner+"引发的")+(source.isBlank()?"一声爆炸":localized(source)+"炸开了")+"，地面没有留下缺口。";
        String lost=count+" 格"+(material.isBlank()?"方块":material);
        String after="，冲击掀走了 "+lost+"。";
        return switch(source) {
            case "entity.minecraft.creeper" -> "苦力怕引爆了自己，"+lost+"随之崩碎。";
            case "entity.minecraft.tnt" -> (owner.isBlank()?"一块 TNT 轰然炸开":owner+"引爆了 TNT")+after;
            case "entity.minecraft.tnt_minecart" -> "一辆装满 TNT 的矿车炸开了"+after;
            case "entity.minecraft.end_crystal" -> "一枚末地水晶碎裂，连同 "+lost+"一起化为齑粉。";
            case "entity.minecraft.wither_skull" -> (owner.isBlank()?"一颗":owner+"射出的")+"凋灵之首炸开了"+after;
            case "entity.minecraft.fireball" -> (owner.isBlank()?"一团":owner+"射出的")+"火球炸开了"+after;
            case "entity.minecraft.wither" -> "凋灵掀起的冲击震碎了 "+lost+"。";
            case "" -> (owner.isBlank()?"一股不知从何而来的":owner+"引发的")+"冲击掀走了 "+lost+"。";
            default -> (owner.isBlank()?"":owner+"的")+localized(source)+"引发了爆炸"+after;
        };
    }

    private static String anomaly(String victim,String detail,int progress) {
        if ("flatten".equals(detail)) return "大运碾过了"+victim+"，只留下一片薄纸。";
        String cause=detail.contains("Kindness")?"善良之剑":detail.contains("Madubiao")?"马騳骉":
            detail.contains("Bitter")?"苦闷马铃薯":detail.contains("MEME-007") || detail.contains("Impostor")?"伪人":detail;
        if(cause.isBlank()) cause="一种未知模因";
        return victim+(progress>=100?"已被"+cause+"彻底同化。":"沾上了"+cause+"的模因，同化已达 "+progress+"%。");
    }

    private static String injury(String actor,String victim,String cause,boolean death) {
        String end=death?"丧了命":"受了伤";
        String from=actor.isBlank()?"":actor+"的";
        return switch(cause) {
            case "fall","stalagmite" -> victim+"从高处坠下"+(death?"，没能再站起来":"");
            case "inFire","onFire" -> victim+"被火焰吞没"+(death?"，没能逃脱":"");
            case "lava" -> victim+"落进了熔岩"+(death?"，再没上来":"");
            case "drown" -> victim+(death?"在水下咽下了最后一口气":"在水下呛了水");
            case "lightningBolt" -> "一道雷击中了"+victim+(death?"，命数就此断绝":"");
            case "arrow","trident" -> victim+(death?"死于":"被")+from+("arrow".equals(cause)?"箭":"三叉戟")+(death?"":"击中");
            case "starve" -> victim+(death?"活活饿死了":"饥肠辘辘");
            case "blast.tnt" -> (actor.isBlank()?"一块":actor+"引爆的 ")+"TNT "+(death?"炸死了":"炸伤了")+victim;
            case "blast.tnt_minecart" -> "一辆 TNT 矿车炸开，"+victim+(death?"没能逃过这一劫":"被碎片击伤");
            case "blast.creeper" -> (actor.isBlank()?"苦力怕":actor)+"引爆了自己，"+victim+(death?"没能逃过这一劫":"被爆风所伤");
            case "blast.end_crystal" -> "末地水晶炸裂，"+victim+"在爆炸中"+end;
            case "blast.fireball","blast.wither_skull" -> (actor.isBlank()?"":actor+"射出的")
                    +("blast.fireball".equals(cause)?"火球":"凋灵之首")+(death?"炸死了":"炸伤了")+victim;
            case "explosion","explosion.player" -> victim+"在"+(actor.isBlank()?"":actor+"引发的")+"爆炸中"+end;
            case "inWall" -> victim+"被困在方块里"+(death?"，窒息而亡":"");
            case "fireball","unattributedFireball" -> victim+"被"+(actor.isBlank()?"一团":actor+"射出的")+"火球"+(death?"夺去了性命":"击中");
            case "magic","indirectMagic" -> victim+"被"+from+"魔法"+(death?"夺去了性命":"击伤");
            case "anvil","fallingBlock","fallingStalactite" -> victim+"被落下的"+("anvil".equals(cause)?"铁砧":"方块")+(death?"砸死了":"砸中");
            case "outOfWorld","fellOutOfWorld" -> victim+"坠入了虚空";
            case "wither" -> victim+"受凋零侵蚀"+(death?"，走到了尽头":"");
            case "cactus" -> victim+"被仙人掌扎伤"+(death?"，没能撑过去":"");
            default -> actor.isBlank() || actor.equals(victim)
                    ? victim+(death?"的命数在此终结":"在此受了伤")
                    : actor+(death?"杀死了":"击伤了")+victim;
        };
    }

    static String tell(Mark m) {
        return tell(m.entry());
    }

    static String tell(RealityLogEntry.ClientView m) {
        if(m.redacted() || (m.subject().isBlank() && m.object().isBlank() && m.detail().isBlank()
                && !"EXPLOSION".equals(m.categoryName()))) return AuthorManuscriptScreen.formatFriendlyLogTitle(m);
        String a=localized(m.subject()),b=localized(m.object()),d=m.detail();
        return switch(m.categoryName()) {
            case "EXPLOSION" -> "sneeze".equals(d)?"苦力怕只是打了个喷嚏。":
                    d.startsWith("street#")?"一声钟响，这条街的 "+d.substring(7)+" 处缺口合拢了。":
                    "mended".equals(d)?"一声钟响，刚刚炸开的缺口又合上了。":explosion(m.object(),a,localized(d),m.count());
            case "TERRAIN" -> {
                String material=name("block",m.object());
                String n=m.count()==1?"一":String.valueOf(m.count());
                yield switch(d) {
                    case "break" -> a+"从这里挖走了"+n+"格"+material+"。";
                    case "place" -> a+"在这里放下了"+n+"格"+material+"。";
                    default -> "沿着"+a+"留下的痕迹，出现了"+n+"格"+material+"。";
                };
            }
            case "DEATH" -> injury(a,b,d,true)+"。";
            case "DAMAGE" -> "ink_water".equals(d)?b+"从高处坠下，所幸落脚处还有一格水。":
                    "ink_bell".equals(d)?"这一箭擦过"+b+"，敲响了钟。":
                    "graze".equals(d)?"这一击擦过了"+b+"。":
                    "healed".equals(d)?(m.count()==0?b+"的伤口已然愈合。":b+"恢复了 "+hearts(m.count())+" 点生命。"):m.count()==0
                ? b+"躲过一劫，毫发无伤。":injury(a,b,d,false)+"，损失了 "+hearts(m.count())+" 点生命。";
            case "ITEM" -> {
                String stack=m.count()+" 个"+name("item",m.object());
                yield a.isBlank()?stack+"落在了这里。":a+("craft".equals(d)?"合成了 ":"拾起了 ")+stack+"。";
            }
            case "SPAWN" -> (m.count()>1?m.count()+" 个":"")+name("entity",m.subject())+"在这里现身。";
            case "TARGET" -> switch(d) {
                case "landed" -> (a.isBlank()?"":a+"射出的")+b+"落在了这里。";
                case "deflected" -> (a.isBlank()?"":a+"射出的")+b+"被挡了下来。";
                case "ink_bell" -> "这一箭敲响了钟。";
                case "clear" -> a+"放弃了对"+b+"的追赶。";
                case "allied" -> a+"不再追赶"+b+"，转身成了执笔人的友军。";
                default -> a+"盯上了"+b+"。";
            };
            case "STORY" -> switch (d) {
                case "resented" -> b+"还记得"+a+"伤过自己。";
                case "witnessed" -> b+"记得"+a+"杀害过村里的人。";
                case "forgiven" -> b+"原谅了"+a+"，只此一次。";
                default -> d.startsWith("trade#")?a+"从"+b+"手里买下了"+localized(d.substring(6))+"。":AuthorManuscriptScreen.formatFriendlyLogTitle(m);
            };
            case "ENTITY" -> "笔尖曾在这里记下"+a+"的模样。";
            case "ANOMALY" -> anomaly(a,d,m.count());
            default -> AuthorManuscriptScreen.formatFriendlyLogTitle(m);
        };
    }

    static String hearts(int tenths) {
        return tenths%10==0?Integer.toString(tenths/10):String.format(Locale.ROOT,"%.1f",tenths*.1);
    }
}
