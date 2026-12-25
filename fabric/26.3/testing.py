"""Only applied to the opt-in GameTest suites and the disposable client journey."""
import re

def client(s):
    s=s.replace('next("PASS");\n                mc.stop();','next("precision passed");')
    s=s.replace('        if(phase==10 &&', """        if(phase==11) {
            if(com.abovethememe.client.gui.ThreadJourney.tick(mc,name->shoot(mc,name))) {
                next("PASS");
                mc.stop();
            }
            return;
        }
        if(phase==10 &&""")
    s = s.replace('net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register(',
                  'net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast('
                  'net.minecraft.resources.Identifier.parse("abovethememe:test_items"),')
    s = s.replace('gui.renderItem(', 'gui.item(').replace('gui.renderTooltip(', 'gui.setTooltipForNextFrame(')
    s = s.replace('mc.getOverlay()', 'mc.gui.overlay()')
    s = re.sub(r'GameType.CREATIVE,false,Difficulty.PEACEFUL,true,\s*new GameRules\(\),',
               'GameType.CREATIVE,new LevelSettings.DifficultySettings(Difficulty.PEACEFUL,false,false),true,',s)
    s = s.replace('getOrThrow(WorldPresets.FLAT).createWorldDimensions()', 'getOrThrow(WorldPresets.FLAT).value().createWorldDimensions()')
    s = s.replace('pilot.level().setDayTime(1800);',
                  'pilot.level().dimensionType().defaultClock().ifPresent(clock->pilot.level().clockManager().setTotalTicks(clock,1800));')
    s = re.sub(r'keyPress\(window,key,0,([01]),0\)', r'keyPress(window,\1,new net.minecraft.client.input.KeyEvent(key,0,0))',s)
    s = s.replace('mc.gui.hud.isHidden()=true;', 'if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();')
    return s.replace('mc.gameRenderer.mainRenderTarget(),\n', 'mc.gameRenderer.mainRenderTarget(),1,\n')


def translate(name,s,calls):
    if name == 'PhotoWorldsMixin':
        return s.replace('method_40377','lambda$create$1')
    if name == 'FabricClientTest': return client(s)
    if not (name.endswith('Test') or name in ('CarrierArena','FabricGameTests')): return s
    if '@GameTest(' in s:
        s = s.replace('import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;', '')
        s = s.replace(' implements FabricGameTest {', ' {').replace('@GameTest(template=EMPTY_STRUCTURE)','@GameTest')
        if 'import net.fabricmc.fabric.api.gametest.v1.GameTest;' not in s:
            s=s.replace('\n','\nimport net.fabricmc.fabric.api.gametest.v1.GameTest;\n',1)
        s = re.sub(r'(@GameTest(?:\([^\)]*\))?\s+public )static (void )',r'\1\2',s)
        # The photo pig walks beyond the structure. Its destination can be inside
        # another test's cleanup volume when legacy batches share an environment.
        s = s.replace('batch="fabric_photo"', 'environment="abovethememe:photo"')
        s = re.sub(r'@GameTest\([^)]+\)',lambda m:
                   re.sub(r',\s*batch\s*=\s*"[^"]+"','',m[0]).replace('template','structure').replace('timeoutTicks','maxTicks'),s)
        s = s.replace('@GameTest(structure="abovethememe:arena")', '@GameTest(structure="abovethememe:arena",maxTicks=100)')
    s = re.sub(r'(EntityTypes\.\w+\.create)\((world|s\.level)\)', r'\1(\2,net.minecraft.world.entity.EntitySpawnReason.COMMAND)',s)
    s = s.replace('net.minecraft.server.level.com.abovethememe.fabric.', 'com.abovethememe.fabric.')
    s = re.sub(r'(?m)^(\s*)moveTo\(',r'\1snapTo(',s)
    s = s.replace('protected void dropEquipment() {}','protected void dropEquipment(net.minecraft.server.level.ServerLevel level) {}')
    s = s.replace('loaded.load(com.abovethememe.fabric.StorageIO.save(', 'com.abovethememe.fabric.StorageIO.load(loaded,com.abovethememe.fabric.StorageIO.save(')
    s = s.replace('truck.load(state);','com.abovethememe.fabric.StorageIO.load(truck,state);')
    s = s.replace('result.getObject() == last','result.consumesAction() && a.getItemInHand(hand) == last')
    s = s.replace('book.save(new CompoundTag(),h.getLevel().registryAccess())','book.save(new CompoundTag())')
    s = s.replace('s.oven.saveWithId(', 's.oven.saveWithoutMetadata(').replace('getShortOr("CookTime", (short)0)', 'getIntOr("cooking_time_spent",0)')
    s = s.replace('inventoryTick(paper,p.level(),p,0,false)', 'inventoryTick(paper,p.level(),p,null)')
    s = s.replace('IMPOSTOR.get().create(h.getLevel())','IMPOSTOR.get().create(h.getLevel(),net.minecraft.world.entity.EntitySpawnReason.COMMAND)')
    s = s.replace('chicken.load(com.abovethememe.fabric.StorageIO.save(', 'com.abovethememe.fabric.StorageIO.load(chicken,com.abovethememe.fabric.StorageIO.save(')
    if name=='KnifeTraitPartsGameTest':
        s = s.replace('save.putShort("CookTime",','save.putInt("cooking_time_spent",').replace('save.putShort("CookTimeTotal",','save.putInt("cooking_total_time",')
    if name == 'CrosshairTest':
        s=s.replace('.swinging &&','.getCurrentSwing()!=null &&')
    if name == 'InchDriveTest':
        def drive(match):
            side,forward,jump,sneak = match.groups()
            bits = [forward=='1',forward=='-1',side=='1',side=='-1',jump=='true',sneak=='true',False]
            return 'setLastClientInput(new net.minecraft.world.entity.player.Input('+','.join(str(b).lower() for b in bits)+'))'
        s = re.sub(r'setPlayerInput\((-?\d),(-?\d),(true|false),(true|false)\)',drive,s)
    return s
