package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

/** The two client presentation channels never replace a gameplay callback,
 * recipe, animation query used by combat, inventory or stored resources. */
public final class ItemLooks implements RuleLayer {
    static final String PREFIX="appearance:";
    static final String LIST="above$appearance", SKIN=LIST+"_surface", GESTURE=LIST+"_pose";
    private static final String BODY="held_appearance/", BARE="body_surface_cut/", COAT="coat";

    public static final String HIDE="abovethememe:body/";
    static final String EDIT=PREFIX+"wear/";
    private static final String BASE="surface", POSE="pose";
    private static final String SURFACE_HINT="只换底图，保留形状和功能。可转给物品、方块或生物。身体表面按原模型铺图，独立渲染器可能保留原貌。";
    private static final String POSE_HINT="只改手部动作，不赋予格挡、进食或发射效果。非人形骨骼没有手臂挂点时保留原动作。";
    private static final String HOW="物品直接使用。贴给玩家或生物后作用于手里使用的物品。后贴优先，可逐张取回。";
    private static final ThreadLocal<ItemStack> STARTING=new ThreadLocal<>();

    public static boolean isGraftedAppearance(String key) {
        return key.startsWith(BODY);
    }

    @Override public String prefix() { return PREFIX; }

    private record Piece(String channel,UUID id,UseAnim pose,String item) {
        String key() { return channel+"/"+id+"/"+pose.name()+"/"+item; }
        String label() {
            if (surface(channel)) return "表面材质";
            return "持用动作 · "+switch(pose) {
                case BOW -> "拉弓";
                case CROSSBOW -> "装弩";
                case BLOCK -> "格挡";
                case SPEAR -> "蓄势投掷";
                case DRINK -> "饮用";
                case EAT -> "进食";
                case TOOT_HORN -> "吹角";
                case BRUSH -> "刷扫";
                case SPYGLASS -> "举镜";
                default -> pose.name();
            };
        }
        String detail() { return surface(channel) ? SURFACE_HINT : POSE_HINT; }
        String target() { return surface(channel) ? (channel.equals(COAT) ? "贴身" : "随手") : ""; }
        ItemStack paper() { return ConceptRules.paper(PREFIX+key(),label()+" · "+display(item),surface(channel) ? detail() : detail()+HOW); }
    }

    private static boolean surface(String channel) { return BASE.equals(channel) || COAT.equals(channel); }

    public static String donor(LivingEntity living) {
        var type=BuiltInRegistries.ENTITY_TYPE.getKey(living.getType());
        return HIDE+type.getNamespace()+"/"+living.getUUID()+"/"+living.getId()+"/"+type.getPath();
    }
    private static String display(String id) {
        if (!id.startsWith(HIDE)) return id;
        String[] fields=id.substring(HIDE.length()).split("/",4);
        return fields.length==4 ? fields[0]+":"+fields[3] : "身体表面";
    }
    private static String removed(LivingEntity living) {
        var cap=SeveredCapabilityProvider.get(living).orElse(null);
        if (cap!=null) for (String key:cap.getSeveredKeys()) if (key.startsWith(BARE)) return key;
        return null;
    }
    private static boolean change(LivingEntity living,String token,boolean cut) {
        var cap=SeveredCapabilityProvider.get(living).orElse(null);
        if (cap==null) return false;
        if (cut) {
            if (removed(living)!=null) return false;
            cap.addSeveredKey(BARE+token);
        } else {
            if (!cap.getSeveredKeys().remove(BARE+token)) return false;
            cap.getSeveredKeys().removeIf(k -> k.startsWith(BODY) && k.length() > BODY.length()+9
                    && samePiece(k.substring(BODY.length()+9), token));
        }
        SeveredCapabilityProvider.syncToPersistentData(living,cap);
        ConceptKnifeDispatcher.syncSever(living);
        return true;
    }

    /** Toggle only the endpoint for a living receiver. Original items and
     * blocks still recognize the exact same ticket in either mode. */
    private static Piece ticket(ItemStack stack) {
        if (!ConceptRules.special(stack)) return null;
        String key=ConceptRules.key(stack);
        var part=key.startsWith(PREFIX) ? read(key.substring(PREFIX.length())) : null;
        return part!=null && surface(part.channel) ? part : null;
    }
    static String hint(ItemStack stack) {
        var part=ticket(stack);
        return part==null ? "" : (part.channel.equals(COAT) ? "贴身 · 身体表面" : "随手 · 手持物表面")
                +"。主手持刀解构副手纸可切换。";
    }
    private static String edit(Piece part) { return EDIT+part.channel+"/"+part.id; }
    public static boolean switchRow(TraitEntry row) {
        return row.kind()==KIND_RULE && row.keyId()!=null && row.keyId().startsWith(EDIT);
    }
    public static String switchLabel(TraitEntry row) {
        return row.keyId().startsWith(EDIT+BASE+"/") ? "贴身" : "随手";
    }
    static boolean configure(Focus f,String key) {
        if (!f.item() || f.stack().getCount()!=1) return false;
        var part=ticket(f.stack());
        if (part==null || !key.equals(edit(part))) return false;
        var next=new Piece(part.channel.equals(COAT) ? BASE : COAT,part.id,part.pose,part.item);
        ConceptRules.write(f.stack()).putString(com.abovethememe.item.JsonTraitPaperItem.TAG_KEY_ID,PREFIX+next.key());
        return true;
    }

    private static boolean standard(UseAnim kind) {
        return switch (kind) {
            case BOW, CROSSBOW, BLOCK, SPEAR, DRINK, EAT, TOOT_HORN, BRUSH, SPYGLASS -> true;
            default -> false;
        };
    }
    private static Piece read(String key) {
        var fields=key.split("/",4);
        if (fields.length!=4 || ResourceLocation.tryParse(fields[3])==null) return null;
        try {
            var pose=UseAnim.valueOf(fields[2]);
            if (!(surface(fields[0]) && pose==UseAnim.NONE || fields[0].equals(POSE) && standard(pose))) return null;
            return new Piece(fields[0],UUID.fromString(fields[1]),pose,fields[3]);
        } catch (IllegalArgumentException invalid) { return null; }
    }

    private static String hole(String channel) { return LIST+"_"+channel; }
    private static ListTag items(ItemStack stack) {
        var root=ConceptRules.data(stack);
        return root==null || !root.contains(LIST,Tag.TAG_LIST) ? null : root.getList(LIST,Tag.TAG_STRING);
    }
    private static boolean samePiece(String key, String token) {
        var piece = read(key);
        return piece != null && piece.id.toString().equals(token);
    }

    static void clearDuplicate(CompoundTag tag, UUID token) {
        var layers = tag.getList(LIST, Tag.TAG_STRING);
        for (int i = layers.size() - 1; i >= 0; --i)
            if (samePiece(layers.getString(i), token.toString())) layers.remove(i);
        if (layers.isEmpty()) tag.remove(LIST);
    }

    static String paint(String row) {
        var p=read(row);
        return p!=null && surface(p.channel) ? p.item : null;
    }
    static ItemStack refund(String row) {
        var p=read(row);
        return p==null ? ItemStack.EMPTY : p.paper();
    }

    private static List<String> mounted(Focus f) {
        if (f.block()) return BlockSurfaces.mounted(f);
        List<String> rows=new ArrayList<>();
        if (f.item()) {
            var entries=items(f.stack());
            if (entries!=null) for (int i=0;i<entries.size();i++) rows.add(entries.getString(i));
        } else if (f.target() instanceof LivingEntity living) {
            SeveredCapabilityProvider.get(living).ifPresent(cap->cap.getSeveredKeys().stream()
                    .filter(ItemLooks::isGraftedAppearance).sorted().forEach(k->rows.add(k.substring(k.indexOf('/',BODY.length())+1))));
        }
        return rows;
    }
    private static boolean store(Focus f,List<String> rows) {
        if (f.item()) {
            var list=new ListTag();
            for (var row:rows) list.add(StringTag.valueOf(row));
            if (list.isEmpty()) ConceptRules.clear(f.stack(),LIST);
            else ConceptRules.write(f.stack()).put(LIST,list);
            return true;
        }
        if (!(f.target() instanceof LivingEntity living)) return false;
        return SeveredCapabilityProvider.get(living).map(cap->{
            cap.getSeveredKeys().removeIf(ItemLooks::isGraftedAppearance);
            for (int i=0;i<rows.size();i++)
                cap.addSeveredKey(BODY+String.format(java.util.Locale.ROOT,"%08x",i)+"/"+rows.get(i));
            SeveredCapabilityProvider.syncToPersistentData(living,cap);
            ConceptKnifeDispatcher.syncSever(living);
            return true;
        }).orElse(false);
    }

    private static String source(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(); }
    private static Piece original(ItemStack stack,String channel) {
        if (stack.isEmpty() || !BASE.equals(channel) && !POSE.equals(channel)) return null;
        UseAnim kind=UseAnim.NONE;
        if (channel.equals(POSE)) {
            try { kind=stack.getUseAnimation(); }
            catch (RuntimeException | LinkageError incompatible) { return null; }
            if (!standard(kind)) return null;
        }
        return new Piece(channel,null,kind,source(stack));
    }
    private static boolean cut(ItemStack stack,String channel) {
        var tag=ConceptRules.data(stack);
        return tag!=null && tag.hasUUID(hole(channel));
    }

    @Override public void list(Focus f,List<TraitEntry> entries) {
        for (String key:mounted(f)) {
            var part=read(key);
            if (part!=null) entries.add(new TraitEntry(KIND_RULE,0,PREFIX+"take/"+key,
                    "[已嫁接] "+part.label()+(f.target() instanceof LivingEntity && surface(part.channel)
                            ? " · "+part.target() : "")+" · "+display(part.item),
                    part.detail()+(surface(part.channel) ? "后贴优先，可逐张取回。" : HOW),false,display(part.item)));
        }
        if (f.target() instanceof LivingEntity living) {
            var type=BuiltInRegistries.ENTITY_TYPE.getKey(living.getType()).toString();
            entries.add(new TraitEntry(KIND_RULE,0,PREFIX+"living/"+living.getUUID(),
                    "[外观] 身体表面材质 · "+type,"保留原来的模型、动作和装备。取下后为灰白底色。贴回原纸可恢复。",
                    removed(living)!=null,type));
            return;
        }
        if (f.block()) {
            var state=f.level().getBlockState(f.pos());
            if (!BlockSurfaces.supported(state)) return;
            String donor=BlockSurfaces.donor(state);
            entries.add(new TraitEntry(KIND_RULE,0,PREFIX+"block/surface/"+donor,
                    "[外观] 表面材质 · "+donor,SURFACE_HINT,BlockSurfaces.bare(f),donor));
            return;
        }
        if (!f.item()) return;
        var sheet=ticket(f.stack());
        if (sheet!=null) entries.add(new TraitEntry(KIND_RULE,0,edit(sheet),
                "[材质] 贴给生物 · 当前"+sheet.target(),"贴身改变身体底图。随手改变手持物。两种方式都能贴物品和方块。",
                false,display(sheet.item)));
        for (String channel:List.of(POSE,BASE)) {
            var part=original(f.stack(),channel);
            if (part==null) continue;
            entries.add(new TraitEntry(KIND_RULE,0,PREFIX+"item/"+channel+"/"+part.pose.name()+"/"+part.item,
                    "[外观] "+part.label()+" · "+part.item,part.detail(),cut(f.stack(),channel),part.item));
        }
    }

    @Override public ItemStack cut(Focus f,String key) {
        if (key.startsWith("take/")) {
            var row=key.substring(5);
            var part=read(row);
            if (f.block()) return part!=null && BlockSurfaces.take(f,row) ? part.paper() : ItemStack.EMPTY;
            var all=mounted(f);
            if (part==null || !all.remove(row) || !store(f,all)) return ItemStack.EMPTY;
            return part.paper();
        }
        if (f.target() instanceof LivingEntity living) {
            var id=UUID.randomUUID();
            return key.equals("living/"+living.getUUID()) && change(living,id.toString(),true)
                    ? new Piece(COAT,id,UseAnim.NONE,donor(living)).paper() : ItemStack.EMPTY;
        }
        if (f.block()) {
            var state=f.level().getBlockState(f.pos());
            String donor=BlockSurfaces.donor(state);
            var token=UUID.randomUUID();
            return key.equals("block/surface/"+donor) && BlockSurfaces.cut(f,token)
                    ? new Piece(BASE,token,UseAnim.NONE,donor).paper() : ItemStack.EMPTY;
        }
        if (!f.item() || !key.startsWith("item/")) return ItemStack.EMPTY;
        String[] fields=key.split("/",4);
        if (fields.length!=4 || cut(f.stack(),fields[1])) return ItemStack.EMPTY;
        var original=original(f.stack(),fields[1]);
        if (original==null || !fields[2].equals(original.pose.name()) || !fields[3].equals(original.item))
            return ItemStack.EMPTY;
        var part=new Piece(original.channel,UUID.randomUUID(),original.pose,original.item);
        var one=f.stack().getCount()==1 ? f.stack() : f.stack().split(1);
        ConceptRules.write(one).putUUID(hole(part.channel),part.id);
        if (one!=f.stack()) ConceptKnifeDispatcher.giveOrDrop(f.level(),f.actor(),f.actor(),one);
        return part.paper();
    }

    static boolean restores(Focus f,ItemStack stack,String key) {
        if (!key.startsWith(PREFIX)) return false;
        var part=read(key.substring(PREFIX.length()));
        if (part==null) return false;
        if (f!=null && f.block()) return BlockSurfaces.hasCut(f,part.id,surface(part.channel));
        if (f!=null && f.target() instanceof LivingEntity living)
            return surface(part.channel) && part.item.startsWith(HIDE) && (BARE+part.id).equals(removed(living));
        String channel=surface(part.channel) ? BASE : part.channel;
        return stack!=null && !stack.isEmpty() && cut(stack,channel)
                && part.id.equals(ConceptRules.data(stack).getUUID(hole(channel)));
    }

    @Override public boolean apply(Focus f,ItemStack paper,String key) {
        var part=read(key);
        if (part==null) return false;
        if (f.block()) return BlockSurfaces.give(f,key,part.id,surface(part.channel));
        if (surface(part.channel) && f.target() instanceof LivingEntity living && part.item.startsWith(HIDE)
                && change(living,part.id.toString(),false)) return true;
        String channel=surface(part.channel) ? BASE : part.channel;
        if (f.item() && cut(f.stack(),channel)
                && part.id.equals(ConceptRules.data(f.stack()).getUUID(hole(channel)))) {
            clearDuplicate(ConceptRules.write(f.stack()), part.id);
            ConceptRules.clear(f.stack(),hole(channel));
            return true;
        }
        var all=mounted(f);
        if (all.contains(key)) return false;
        all.add(key);
        return store(f,all);
    }

    // Item-local assignments win over the wearer's style. Only the visuals
    // look here. In particular shield checks still get the actual UseAnim.
    private static Piece selected(ItemStack stack,LivingEntity actor,String channel) {
        var list=items(stack);
        if (list!=null) for (int i=list.size()-1;i>=0;i--) {
            String key=list.getString(i);
            if (key.startsWith(channel+"/") || channel.equals(BASE) && key.startsWith(COAT+"/")) return read(key);
        }
        if (actor==null) return null;
        var cap=SeveredCapabilityProvider.get(actor).orElse(null);
        if (cap==null) return null;
        String best=null;
        for (String k:cap.getSeveredKeys()) {
            if (k.startsWith(BODY) && k.startsWith(channel+"/",BODY.length()+9) && (best==null || best.compareTo(k)<0)) best=k;
        }
        return best==null ? null : read(best.substring(BODY.length()+9));
    }
    /** null means native rendering. NONE means the native action was removed. */
    public static UseAnim pose(ItemStack stack,LivingEntity user) {
        var piece=selected(stack,user,POSE);
        return piece!=null ? piece.pose : cut(stack,POSE) ? UseAnim.NONE : null;
    }
    public static String body(LivingEntity actor) {
        var piece=selected(ItemStack.EMPTY,actor,COAT);
        return piece!=null ? piece.item : removed(actor)!=null ? "" : null;
    }

    /** null = native, empty = unpainted, otherwise resolve the donor in the current pack. */
    public static String surface(ItemStack stack,LivingEntity user) {
        var piece=selected(stack,user,BASE);
        return piece!=null ? piece.item : cut(stack,BASE) ? "" : null;
    }

    // Only supply a clock during a cosmetic right click on an inert item.
    // A pose paper must not turn a stick into food or a chargeable weapon.
    static boolean hold(ItemStack stack) { return STARTING.get()==stack; }
    public static boolean styled(ItemStack stack,LivingEntity user) { return selected(stack,user,POSE)!=null; }
    static void begin(net.minecraft.world.entity.player.Player player,net.minecraft.world.InteractionHand hand,ItemStack stack) {
        STARTING.set(stack);
        try { player.startUsingItem(hand); }
        finally { STARTING.remove(); }
    }
}
