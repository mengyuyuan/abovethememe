"""Rule editing, respawn ownership, entity callbacks and chunk coordinate changes."""
import re
FAB = "com.abovethememe.fabric."
RULES = "net.minecraft.world.level.gamerules."
def translate(name,s,calls):
    if name == 'ServerGamePacketListenerImplMixin':
        s=s.replace('method="handleInteract",at=', 'method={"handleInteract","handleAttack"},at=')
    if name == 'SurfaceRoute':
        s=s.replace('mob.doHurtTarget(target)', 'mob.doHurtTarget(level,target)')
    if name == "AuthorWorldLawManager":
        s = s.replace("GameRules.visitGameRuleTypes(new GameRules.GameRuleTypeVisitor()", "rules.visitGameRuleTypes(new "+RULES+"GameRuleTypeVisitor()")
        for kind in ("Boolean","Integer"):
            s = s.replace(f"GameRules.Key<GameRules.{kind}Value> key, GameRules.Type<GameRules.{kind}Value> type", RULES+f"GameRule<{kind}> key")
        s = s.replace("key.getId()", "key.id()").replace("rules.getBooleanOr(key, false)", "rules.get(key)").replace("rules.getIntOr(key, 0)", "rules.get(key)")
        s = s.replace("randomTickSpeed","random_tick_speed").replace("spawnRadius","respawn_radius")
    s = re.sub(r'\.getRule\((key|GameRules\.\w+)\)\.set\(', r'.set(\1, ', s)
    s = re.sub(r'\.set\(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, (true|false|parseBool\(v, true\)),',
               r'.set(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, \1 ? 128 : 0,',s)
    s = s.replace('victim.level().getGameRules()', 'victim.level().getServer().getGameRules()')
    s = s.replace(".hasPermissions(2)",".permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)")
    s = s.replace(".getSharedSpawnPos()",".getRespawnData().pos()").replace(".getSharedSpawnAngle()",".getRespawnData().yaw()")
    s = s.replace(".getNormal()",".getUnitVec3i()").replace("Direction.getNearest(","Direction.getApproximateNearest(")
    s = s.replace("BuiltInRegistries.BLOCK.asLookup()","BuiltInRegistries.BLOCK")
    s = calls(s,re.compile(r'\.isSolidRender\('),lambda m,a: '.isSolidRender()' if len(a)==2 else None)
    s = calls(s,re.compile(r'\.startRiding\('),lambda m,a: '.startRiding('+', '.join(a)+', true)' if len(a)==2 else None)
    s = calls(s,re.compile(r'\b(\w+)\.setRespawnPosition\('),
              lambda m,a:FAB+'Gameplay.spawn('+m[1]+', '+', '.join(a)+')' if len(a)==5 else None)
    for method,prop,otherwise in [('getRespawnPosition','respawnData().pos()','null'),
                                   ('getRespawnAngle','respawnData().yaw()','0f'),
                                   ('isRespawnForced','forced()','false'),
                                   ('getRespawnDimension','respawnData().dimension()','net.minecraft.world.level.Level.OVERWORLD')]:
        s = re.sub(r'\b(\w+)\.'+method+r'\(\)',r'(\1.getRespawnConfig() == null ? '+otherwise+r' : \1.getRespawnConfig().'+prop+')',s)
    def chunk(m,a):
        if len(a)!=1: return None
        method='unpack' if a[0] in ('key','packed','chunkKey','chunk','id') or 'getLongOr(' in a[0] else 'containing'
        return m[1]+'.'+method+'('+a[0]+')'
    s = calls(s,re.compile(r'new ((?:net\.minecraft\.world\.level\.)?ChunkPos)\('),chunk)
    if "ChunkPos" in s:
        s = re.sub(r'\b(cp|playerChunk)\.([xz])\b(?!\()',r'\1.\2()',s)
        if name in ('Scene','TrailColumns','PhotoFocus'):
            s = re.sub(r'\b(pos|center)\.([xz])\b(?!\()',r'\1.\2()',s)
    if name in ('SpatialRiftEntity','WirePulseEntity','SpineProjection','DragonCarriage','KindnessSwordEntity'):
        s = s.rstrip()[:-1]+'''
    @Override public boolean hurtServer(net.minecraft.server.level.ServerLevel world,
                                         net.minecraft.world.damagesource.DamageSource source,float amount) {
        if (!isInvulnerableToBase(source)) markHurt();
        return false;
    }
}
'''
    if name == "StationWitness":
        s = s.replace('hasRestriction()', 'hasHome()').replace('restrictTo(', 'setHomeTo(').replace('getRestrictCenter()', 'getHomePosition()')
    if name == "ImpostorEntity":
        # The disguised wheat goal reads this attribute even on a non-animal mob.
        s = s.replace('return PathfinderMob.createMobAttributes()', 'return PathfinderMob.createMobAttributes()\n                .add(Attributes.TEMPT_RANGE)')
        s = s.replace('mapVillagerProfessionToVariant(VillagerProfession prof)', 'mapVillagerProfessionToVariant(net.minecraft.resources.ResourceKey<VillagerProfession> prof)')
        s = s.replace('getVillagerData().getProfession()', 'getVillagerData().profession().unwrapKey().orElse(null)')
        s = s.replace('void customServerAiStep()', 'void customServerAiStep(net.minecraft.server.level.ServerLevel aiLevel)').replace('super.customServerAiStep();', 'super.customServerAiStep(aiLevel);')
    if name in ('DayunFlatEntity','DayunTruckEntity','KindnessSwordEntity','SlicedBlockEntity'):
        s = s.replace('boolean canBeCollidedWith()', 'boolean canBeCollidedWith(net.minecraft.world.entity.Entity other)')
        s = s.replace('InteractionResult interact(Player player, InteractionHand hand)', 'InteractionResult interact(Player player, InteractionHand hand, net.minecraft.world.phys.Vec3 location)')
    return s
