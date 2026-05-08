package coreteleport;

import arc.*;
import arc.scene.ui.layout.*;
import mindustry.*;
import mindustry.content.*;
import mindustry.game.EventType.*;
import mindustry.mod.*;
import mindustry.world.*;
import coreteleport.blocks.*;

public class CoreTeleportMod extends Mod {
    
    public static Block coreSender;
    public static Block coreRelay;
    
    public CoreTeleportMod() {
        Log.info("[CoreTeleportMod] Loaded.");
        
        Events.on(ClientLoadEvent.class, e -> {
            // UI initialization if needed
        });
    }
    
    @Override
    public void loadContent() {
        Log.info("[CoreTeleportMod] Loading content...");
        
        coreSender = new CoreSender();
        coreRelay = new CoreRelay();
        
        Log.info("[CoreTeleportMod] Content loaded.");
    }
}
