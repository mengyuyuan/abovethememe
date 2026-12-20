"""Items that used to have their own subclass now share Item, with per-stack components."""
import re
G='com.abovethememe.fabric.Gear.'
D='net.minecraft.core.component.DataComponents.'
T='net.minecraft.tags.ItemTags.'
IT='net.minecraft.world.item.Item'
def translate(name,s,calls):
    s = re.sub(r'^import net\.minecraft\.world\.item\.(?:ArmorItem|AnimalArmorItem|DiggerItem|TieredItem|SwordItem|AxeItem|PickaxeItem|HoeItem|ShovelItem|BannerPatternItem|ElytraItem|EnchantedBookItem|SuspiciousStewItem);\s*\n','',s,flags=re.M)
    if 'ArmorItem' in s:
        if name == 'ArmorShell':
            s=s.replace("static ArmorItem item(", "static "+IT+" item(")
            s=re.sub(r'return key!=null && (.+?) instanceof ArmorItem armor \? armor : null;',r'return key==null ? null : '+G+r'armorItem(\1);',s)
            s = s.replace("armor.getEquipmentSlot()",G+"slot(stack)",3)
            s = s.replace("stack.getItem() instanceof ArmorItem armor",G+"armor(stack)")
        elif name == 'WearableRules':
            s=s.replace('item instanceof ArmorItem armor && armor.getMaterial()==ArmorMaterials.GOLD', 'item.getDefaultInstance().is('+T+'PIGLIN_SAFE_ARMOR)')
            s=s.replace('((ArmorItem)item).getEquipmentSlot()',G+'slot(item)').replace('armor.getEquipmentSlot()',G+'slot(item)').replace('item instanceof ArmorItem armor',G+'armor(item)')
        elif name == 'BorrowedArmorPacket':
            s=s.replace("Piece(ArmorItem item,","Piece("+IT+" item,").replace("stack.getItem() instanceof ArmorItem armor",G+"armor(stack)")
            s=s.replace("armor.getEquipmentSlot()",G+"slot(stack)").replace("new Piece(armor,", "new Piece(stack.getItem(),")
            s=s.replace("if (!(BuiltInRegistries.ITEM.byId(buf.readVarInt()) instanceof ArmorItem item) || item.getEquipmentSlot()", "var item=BuiltInRegistries.ITEM.byId(buf.readVarInt());\n            if (!"+G+"armor(item) || "+G+"slot(item)")
        elif name == 'ConceptItemGrafting':
            s=re.sub(r'target\.getItem\(\) instanceof ArmorItem (?:ai|armor)\b',G+'armor(target)',s)
            s=s.replace('ai.getEquipmentSlot()',G+'slot(target)').replace('armor.getEquipmentSlot()',G+'slot(target)')
            s=s.replace('origProxyItem instanceof ArmorItem piece',G+'armor(pe.proxy)').replace('piece.getEquipmentSlot()',G+'slot(pe.proxy)')
        elif name == "ItemCallbacks":
            s=s.replace('type == ArmorItem.class', 'type == Item.class')
            # The serialized method descriptors used for inspection must match
            # the 26.3 item methods too, independently of adapting call sites.
            s=re.sub(r'"method_\d+"', 'null', s)
            s=s.replace('"hurtEnemy", null, boolean.class', '"hurtEnemy", null, void.class')
            s=s.replace('"releaseUsing", null, void.class', '"releaseUsing", null, boolean.class')
            s=re.sub(r'("inventoryTick", null, void.class, ItemStack.class, )Level.class, Entity.class,\s+int.class, boolean.class',
                     r'\1net.minecraft.server.level.ServerLevel.class, Entity.class, net.minecraft.world.entity.EquipmentSlot.class',s)
            s=s.replace('"canAttackBlock", null, boolean.class, net.minecraft.world.level.block.state.BlockState.class, Level.class, BlockPos.class, Player.class',
                        '"canDestroyBlock", null, boolean.class, ItemStack.class, BlockState.class, Level.class, BlockPos.class, LivingEntity.class')
        elif name == "MountProfile":
            s=s.replace('item instanceof AnimalArmorItem',G+'slot(item)==net.minecraft.world.entity.EquipmentSlot.BODY')
            s=s.replace('stack.getItem() instanceof AnimalArmorItem armor',G+'slot(stack)==net.minecraft.world.entity.EquipmentSlot.BODY')
            s=s.replace('getIntOr(item, 0)','getInt(item)')
        s=re.sub(r'\b(\w+)(?:\.getItem\(\))? instanceof ArmorItem\b',G+r'armor(\1)',s)
    s=re.sub(r'(\b(?:other|armor|earlier|item)|ArmorShell\.item\(\w+\))\.getEquipmentSlot\(\)',G+r'slot(\1)',s)
    s=s.replace("item instanceof net.minecraft.world.item.Equipable",G+"slot(item)!=null")
    s=s.replace("origProxyItem instanceof net.minecraft.world.item.Equipable wearable",G+"slot(proxy)!=null").replace("wearable.getEquipmentSlot()",G+"slot(proxy)")
    s=s.replace("stack.getItem() instanceof EnchantedBookItem", "stack.has("+D+"STORED_ENCHANTMENTS)")
    s=s.replace("target.getItem() instanceof ElytraItem", "target.has("+D+"GLIDER)")
    s=re.sub(r'(\w+)\.getItem\(\) instanceof (?:net\.minecraft\.world\.item\.)?SuspiciousStewItem',r'\1.has('+D+'SUSPICIOUS_STEW_EFFECTS)',s)
    s=s.replace('st.getItem() instanceof TieredItem',G+'tiered(st)')
    s=s.replace('tool.getItem() instanceof net.minecraft.world.item.DiggerItem',G+'tool(tool.getItem())')
    s=s.replace('item instanceof DiggerItem',G+'tool(item)')
    def tool(m):
        st=(m[1].removesuffix('.getItem()') if m[1].endswith('.getItem()') else m[1]+'.getDefaultInstance()')
        return G+'tool('+st+','+T+m[2].upper()+'S)'
    s = re.sub(r'\b((?:event\.getOriginal\(\)|\w+)\.getItem\(\)|item) instanceof (Axe|Shovel|Pickaxe|Sword|Hoe)Item\b',tool,s)
    if "BannerPatternItem" in s:
        s=s.replace('s.getItem() instanceof BannerPatternItem','s.has('+D+'PROVIDES_BANNER_PATTERNS)')
        s=s.replace('stack.getItem() instanceof BannerPatternItem','stack.has('+D+'PROVIDES_BANNER_PATTERNS)')
        s=s.replace('LoomPattern.inLoom(stack,stack.getItem()) instanceof BannerPatternItem',G+'pattern(LoomPattern.inLoom(stack,stack.getItem()))')
        lookup='com.abovethememe.port.Port.registries().lookupOrThrow(net.minecraft.core.registries.Registries.BANNER_PATTERN).getTag('
        s=s.replace('item instanceof BannerPatternItem source && '+lookup+'source.getBannerPattern())',G+'patterns(item)')
        s=s.replace(lookup+'item.getBannerPattern())',G+'patterns(item)')
        s=s.replace(lookup+'template.getBannerPattern())','java.util.Optional.ofNullable(icon.get('+D+'PROVIDES_BANNER_PATTERNS))')
        s=s.replace('icon.getItem() instanceof net.minecraft.world.item.BannerPatternItem template','icon.has('+D+'PROVIDES_BANNER_PATTERNS)')
        s=re.sub(r'(net\.minecraft\.core\.registries\.BuiltInRegistries\.ITEM\.getOptional\(\w+\)\.orElse\(null\)) instanceof BannerPatternItem item',
                 r'(Object)\1 instanceof Item item && '+G+'pattern(item)',s)
        s=s.replace('var text=item.getDisplayName();','var text=Component.translatable(item.getDescriptionId()+".desc");')
    return s
