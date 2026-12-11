package com.gregtechceu.gtceu.integration.map.xaeros;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.integration.map.IWaypointHandler;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.waypoint.WaypointColor;

import java.util.ArrayList;
import java.util.List;

public class XaeroWaypointHandler implements IWaypointHandler {

    private final List<String> knownKeys = new ArrayList<>();

    private static Int2ObjectMap<Waypoint> waypoints() {
        return BuiltInHudModules.MINIMAP.getCurrentSession()
                .getWorldManager()
                .getCustomWaypoints(GTCEu.id(GTCEu.MOD_ID));
    }

    @Override
    public void setWaypoint(String key, String name, int color, ResourceKey<Level> dim, int x, int y, int z) {
        waypoints().put(getIndex(key),
                new WaypointWithDimension(dim, x, y, z, name, name.substring(0, 1), WaypointColor.WHITE));
    }

    @Override
    public void removeWaypoint(String key) {
        waypoints().remove(getIndex(key));
    }

    @Override
    public void clear() {
        knownKeys.clear();
    }

    private int getIndex(String key) {
        if (!knownKeys.contains(key)) {
            knownKeys.add(key);
        }
        return knownKeys.indexOf(key);
    }
}
