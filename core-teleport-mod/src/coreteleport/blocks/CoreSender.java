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

public class CoreSender extends Block {

    private static final float EXPLOSION_RADIUS = 80f;
    private static final float DAMAGE = 500f;

    public CoreSender() {
        super("core-sender");
        size = 3;
        solid = true;
        hasItems = true;
        itemCapacity = 200;
        configurable = true;
        unloadable = true;
        sync = true;

        requirements(Category.effect, with(
            Items.copper, 550,
            Items.titanium, 420,
            "kinetic-alloy", 300,
            Items.phaseFabric, 100
        ));

        consumePower(1000f / 60f);

        buildCostMultiplier = 90f;

        health = 500;

        config(Integer.class, (tile, mode) -> {
            tile.data().putInt("configMode", mode);
        });
    }

    @Override
    public void setStats() {
        super.setStats();
        stats.add(Stat.itemsMoved, StatValues.number(0, StatUnit.itemsSecond, true));
        stats.add(Stat.powerUse, StatValues.power(1000f / 60f));
        stats.add(Stat.buildTime, StatValues.time(90f * 60f));
    }

    @Override
    public void setBars() {
        super.setBars();
        addBar("items", (CoreSenderBuild entity) ->
            new Bar(() -> Pal.items, () -> "Items: " + entity.items.total(),
                () -> (float)entity.items.total() / itemCapacity));
    }

    @Override
    public TextureRegion[] icons(int size) {
        return fullIcons(size);
    }

    @Override
    public void drawPlanRegion(BuildPlan plan, Eachable<BuildPlan> list) {
        Draw.rect(region, plan.drawx(), plan.drawy());
    }

    public class CoreSenderBuild extends Building implements Unloadable {

        private int configMode = 0;

        @Override
        public void created() {
            super.created();
            configMode = data().getInt("configMode", 0);
        }

        @Override
        public byte config() {
            return (byte)configMode;
        }

        @Override
        public Object config() {
            return configMode;
        }

        @Override
        public void updateTile() {
            if (efficiency > 0 && items.total() > 0) {
                CoreBuild core = getClosestCore();
                if (core != null) {
                    for (Item item : content.items()) {
                        int amount = items.get(item);
                        if (amount > 0) {
                            int moved = Math.min(amount, core.block.itemCapacity - core.items.get(item));
                            if (moved > 0) {
                                core.items.add(item, moved);
                                items.remove(item, moved);
                            }
                        }
                    }
                }
            }

            if (timer(timerUnload, 4)) {
                for (int i = 0; i < 4; i++) {
                    Building nearby = world.build(x + Geometry.d4(i).x, y + Geometry.d4(i).y);
                    if (nearby != null && nearby.team == team && nearby.block.hasItems) {
                        if (nearby.items.total() < nearby.block.itemCapacity) {
                            for (Item item : content.items()) {
                                if (items.get(item) > 0 && nearby.items.add(item, 1)) {
                                    items.remove(item, 1);
                                    break;
                                }
                            }
                        }
                    }
                }
            }
        }

        @Override
        public boolean acceptItem(Building source, Item item) {
            return items.get(item) < itemCapacity && (source.block.hasItems || source instanceof CoreBuild);
        }

        @Override
        public int removeStack(Item item, int amount) {
            int removed = Math.min(amount, items.get(item));
            items.remove(item, removed);
            return removed;
        }

        @Override
        public int acceptStack(Item item, int amount, Teamc source) {
            return Math.min(amount, itemCapacity - items.get(item));
        }

        @Override
        public void handleStack(Item item, int amount, Teamc source) {
            items.add(item, amount);
        }

        @Override
        public void onRemoved() {
            super.onRemoved();
            createExplosion();
        }

        private void createExplosion() {
            if (Vars.client.isClient()) return;
            
            float tileSize = Vars.tilesize;
            float xWorld = this.x * tileSize + tileSize / 2f;
            float yWorld = this.y * tileSize + tileSize / 2f;

            Effects.effect(Fx.blastExplosion, Color.valueOf("ffaa00"), xWorld, yWorld, tileSize * 1.5f);

            int range = 1;
            for (int dx = -range; dx <= range; dx++) {
                for (int dy = -range; dy <= range; dy++) {
                    int tx = this.x + dx;
                    int ty = this.y + dy;
                    Building other = world.build(tx, ty);
                    if (other != null && other != this && other.team != team) {
                        other.damage(DAMAGE);
                    }
                }
            }

            Units.nearby(team == Team.derelict ? null : team, xWorld, yWorld, tileSize * 2f, unit -> {
                unit.damage(DAMAGE);
            });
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
        public void draw() {
            super.draw();
            Draw.rect(region, x * Vars.tilesize + Vars.tilesize / 2f, y * Vars.tilesize + Vars.tilesize / 2f);
        }

        @Override
        public BuildingConfiguration getConfiguration() {
            return () -> configMode;
        }

        @Override
        public void write(Write write) {
            super.write(write);
            write.i(configMode);
        }

        @Override
        public void read(Read read, byte revision) {
            super.read(read, revision);
            configMode = read.i();
        }
    }
}
