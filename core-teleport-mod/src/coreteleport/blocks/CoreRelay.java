package coreteleport.blocks;

import arc.*;
import arc.graphics.*;
import arc.graphics.g2d.*;
import arc.math.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import mindustry.content.*;
import mindustry.entities.units.*;
import mindustry.game.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.type.*;
import mindustry.world.*;
import mindustry.world.blocks.storage.*;
import mindustry.world.meta.*;

public class CoreRelay extends Block {

    public static final int MODE_TO_CORE = 0;
    public static final int MODE_FROM_CORE = 1;
    public static final float MAX_DISTANCE = 50f;
    public static final float ITEMS_PER_SECOND = 40f;
    public static final int TICKS_PER_ITEM = (int)(60f / ITEMS_PER_SECOND);

    private TextureRegion regionTopToCore;
    private TextureRegion regionTopFromCore;

    public CoreRelay() {
        super("core-relay");
        size = 2;
        solid = true;
        hasItems = true;
        itemCapacity = 80;
        configurable = true;
        unloadable = true;
        sync = true;

        requirements(Category.effect, with(
            Items.copper, 150,
            Items.titanium, 200,
            "kinetic-alloy", 100,
            Items.phaseFabric, 10
        ));

        consumePower(500f / 60f);

        buildCostMultiplier = 30f;

        health = 500;

        config(Integer.class, (tile, mode) -> {
            tile.data().putInt("relayMode", mode);
        });
    }

    @Override
    public void load() {
        super.load();
        regionTopToCore = Core.atlas.find(name + "-top-to-core");
        regionTopFromCore = Core.atlas.find(name + "-top-from-core");
    }

    @Override
    public void setStats() {
        super.setStats();
        stats.add(Stat.itemsMoved, StatValues.number(ITEMS_PER_SECOND, StatUnit.itemsSecond));
        stats.add(Stat.powerUse, StatValues.power(500f / 60f));
        stats.add(Stat.buildTime, StatValues.time(30f * 60f));
        stats.add(Stat.range, StatValues.number(MAX_DISTANCE, StatUnit.blocks));
    }

    @Override
    public void setBars() {
        super.setBars();
        addBar("items", (CoreRelayBuild entity) ->
            new Bar(() -> Pal.items, () -> "Items: " + entity.items.total(),
                () -> (float)entity.items.total() / itemCapacity));
        addBar("network", (CoreRelayBuild entity) ->
            new Bar(() -> Pal.ammo, () -> entity.isConnected() ? "Connected" : "Disconnected",
                () -> entity.isConnected() ? 1f : 0f));
    }

    @Override
    public TextureRegion[] icons(int size) {
        return fullIcons(size);
    }

    @Override
    public void drawPlanRegion(BuildPlan plan, Eachable<BuildPlan> list) {
        Draw.rect(region, plan.drawx(), plan.drawy());
    }

    public class CoreRelayBuild extends Building {

        private int relayMode = MODE_TO_CORE;
        private boolean connected = false;
        private int transferTimer = 0;
        private Seq<CoreRelayBuild> networkNodes = new Seq<>();

        @Override
        public void created() {
            super.created();
            relayMode = data().getInt("relayMode", MODE_TO_CORE);
        }

        @Override
        public byte config() {
            return (byte)relayMode;
        }

        @Override
        public Object config() {
            return relayMode;
        }

        @Override
        public void updateTile() {
            if (efficiency <= 0) {
                connected = false;
                networkNodes.clear();
                return;
            }

            updateNetwork();
            transferItems();
        }

        private void updateNetwork() {
            networkNodes.clear();
            connected = false;

            CoreBuild closestCore = getClosestCore();
            if (closestCore != null && canConnectTo(closestCore)) {
                connected = true;
                return;
            }

            int range = (int)MAX_DISTANCE;
            for (int dx = -range; dx <= range; dx++) {
                for (int dy = -range; dy <= range; dy++) {
                    if (dx == 0 && dy == 0) continue;

                    int tx = x + dx;
                    int ty = y + dy;
                    Building other = world.build(tx, ty);

                    if (other instanceof CoreRelayBuild relay &&
                        relay.team == team &&
                        relay.relayMode == relayMode &&
                        relay.efficiency > 0 &&
                        Mathf.dst(x, y, tx, ty) <= MAX_DISTANCE) {
                        networkNodes.add(relay);
                        connected = true;
                    }
                }
            }
        }

        private boolean canConnectTo(CoreBuild core) {
            return Mathf.dst(x, y, core.tileX(), core.tileY()) <= MAX_DISTANCE;
        }

        private void transferItems() {
            if (!connected || efficiency <= 0) return;

            transferTimer++;
            if (transferTimer < TICKS_PER_ITEM) return;
            transferTimer = 0;

            if (relayMode == MODE_TO_CORE) {
                transferToCore();
            } else {
                transferFromCore();
            }
        }

        private void transferToCore() {
            if (items.total() <= 0) return;

            CoreBuild core = getClosestCore();
            if (core == null) {
                for (CoreRelayBuild relay : networkNodes) {
                    if (relay.items.total() < relay.itemCapacity) {
                        for (Item item : content.items()) {
                            if (items.get(item) > 0 && relay.items.add(item, 1)) {
                                items.remove(item, 1);
                                break;
                            }
                        }
                        break;
                    }
                }
                return;
            }

            for (Item item : content.items()) {
                if (items.get(item) > 0 && core.items.add(item, 1)) {
                    items.remove(item, 1);
                    break;
                }
            }
        }

        private void transferFromCore() {
            CoreBuild core = getClosestCore();
            if (core == null) return;

            if (items.total() >= itemCapacity) return;

            for (Item item : content.items()) {
                if (core.items.get(item) > 0 && items.add(item, 1)) {
                    core.items.remove(item, 1);
                    break;
                }
            }
        }

        @Override
        public boolean acceptItem(Building source, Item item) {
            if (relayMode == MODE_FROM_CORE) return false;
            return items.get(item) < itemCapacity && source.block.hasItems;
        }

        @Override
        public int removeStack(Item item, int amount) {
            if (relayMode == MODE_FROM_CORE) return 0;
            int removed = Math.min(amount, items.get(item));
            items.remove(item, removed);
            return removed;
        }

        @Override
        public int acceptStack(Item item, int amount, Teamc source) {
            if (relayMode == MODE_FROM_CORE) return 0;
            return Math.min(amount, itemCapacity - items.get(item));
        }

        @Override
        public void handleStack(Item item, int amount, Teamc source) {
            if (relayMode == MODE_TO_CORE) {
                items.add(item, amount);
            }
        }

        public boolean isConnected() {
            return connected && efficiency > 0;
        }

        @Override
        public void draw() {
            super.draw();
            Draw.rect(region, x * Vars.tilesize + Vars.tilesize / 2f, y * Vars.tilesize + Vars.tilesize / 2f);

            TextureRegion topRegion = (relayMode == MODE_TO_CORE) ? regionTopToCore : regionTopFromCore;
            if (topRegion.found()) {
                Draw.rect(topRegion, x * Vars.tilesize + Vars.tilesize / 2f, y * Vars.tilesize + Vars.tilesize / 2f);
            }

            if (connected) {
                Draw.color(Pal.accent);
                Lines.stroke(2f);
                float size = Vars.tilesize * this.size;
                Lines.square(x * Vars.tilesize + Vars.tilesize / 2f,
                    y * Vars.tilesize + Vars.tilesize / 2f, size / 2f - 4f);
                Draw.color();
            }
        }

        private CoreBuild getClosestCore() {
            CoreBuild closest = null;
            float minDst = Float.MAX_VALUE;

            for (CoreBuild core : Vars.state.teams.getActiveCores(team)) {
                float dst = Mathf.dst(this.x, this.y, core.tileX(), core.tileY());
                if (dst < minDst) {
                    minDst = dst;
                    closest = core;
                }
            }

            return closest;
        }

        @Override
        public void write(Write write) {
            super.write(write);
            write.i(relayMode);
            write.bool(connected);
        }

        @Override
        public void read(Read read, byte revision) {
            super.read(read, revision);
            relayMode = read.i();
            connected = read.bool();
        }
    }
}
