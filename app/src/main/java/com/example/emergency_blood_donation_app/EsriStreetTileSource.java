package com.example.emergency_blood_donation_app;

import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase;
import org.osmdroid.util.MapTileIndex;

/**
 * Sumber tile "Esri World Street Map" — tidak butuh API key dan tidak memblokir
 * aplikasi seperti tile.openstreetmap.org (yang membalas HTTP 403 "Access blocked").
 *
 * Catatan format URL Esri: /tile/{z}/{y}/{x}  → urutan y dan x TERBALIK
 * dibanding skema XYZ standar, jadi getTileURLString di-override.
 */
public class EsriStreetTileSource extends OnlineTileSourceBase {

    private static final String[] BASE_URLS = {
            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/"
    };

    public EsriStreetTileSource() {
        super("EsriStreetMap", 0, 19, 256, ".jpg", BASE_URLS);
    }

    @Override
    public String getTileURLString(long pMapTileIndex) {
        final int zoom = MapTileIndex.getZoom(pMapTileIndex);
        final int x    = MapTileIndex.getX(pMapTileIndex);
        final int y    = MapTileIndex.getY(pMapTileIndex);
        // Esri memakai urutan z / row(y) / col(x)
        return getBaseUrl() + zoom + "/" + y + "/" + x;
    }
}
