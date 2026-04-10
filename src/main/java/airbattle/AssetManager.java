/*
 * EN: Data-driven asset catalog loader for 3D viewer glyphs with safe fallback behavior.
 * 中文：3D 观察器资源目录加载器，支持数据驱动与安全回退。
 */
package airbattle;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;

public final class AssetManager {
    public static final String DEFAULT_MANIFEST_PATH = "assets/manifest.properties";

    public record Point2(double x, double y) {}

    public record Point3(double x, double y, double z) {}

    public record MeshFace(List<Integer> indices) {
        public MeshFace {
            indices = List.copyOf(indices);
        }
    }

    public record MeshData(List<Point3> vertices, List<MeshFace> faces, String sourcePath) {
        public MeshData {
            vertices = List.copyOf(vertices);
            faces = List.copyOf(faces);
        }
    }

    public record AssetSpec(
            String assetId,
            String shape,
            double sizeM,
            int red,
            int green,
            int blue,
            List<Point2> points,
            boolean fallback,
            MeshData meshData,
            double materialRoughness,
            double materialMetallic) {}

    private enum LodTier {
        NEAR,
        MID,
        FAR
    }

    private record LodBinding(String nearAssetId, String midAssetId, String farAssetId) {
        String forTier(LodTier tier) {
            return switch (tier) {
                case NEAR -> nearAssetId;
                case MID -> midAssetId;
                case FAR -> farAssetId;
            };
        }
    }

    private static final class MutableLod {
        private String nearAssetId;
        private String midAssetId;
        private String farAssetId;

        void applySingle(String assetId) {
            if (assetId == null || assetId.isBlank()) {
                return;
            }
            nearAssetId = assetId;
            midAssetId = assetId;
            farAssetId = assetId;
        }

        void applyTier(String tier, String assetId) {
            if (assetId == null || assetId.isBlank()) {
                return;
            }
            switch (tier) {
                case "near":
                    nearAssetId = assetId;
                    break;
                case "mid":
                    midAssetId = assetId;
                    break;
                case "far":
                    farAssetId = assetId;
                    break;
                default:
                    break;
            }
        }

        LodBinding toBinding(LodBinding fallback) {
            String near = normalizeAssetId(nearAssetId, fallback.nearAssetId());
            String mid = normalizeAssetId(midAssetId, fallback.midAssetId());
            String far = normalizeAssetId(farAssetId, fallback.farAssetId());
            return new LodBinding(near, mid, far);
        }
    }

    private static final String BUILTIN_ENTITY_ASSET_ID = "__builtin_entity";
    private static final String BUILTIN_MISSILE_ASSET_ID = "__builtin_missile";
    private static final LodBinding BUILTIN_ENTITY_LOD =
            new LodBinding(BUILTIN_ENTITY_ASSET_ID, BUILTIN_ENTITY_ASSET_ID, BUILTIN_ENTITY_ASSET_ID);
    private static final LodBinding BUILTIN_MISSILE_LOD =
            new LodBinding(BUILTIN_MISSILE_ASSET_ID, BUILTIN_MISSILE_ASSET_ID, BUILTIN_MISSILE_ASSET_ID);

    private final Map<String, AssetSpec> assetsById;
    private final Map<String, LodBinding> entityCategoryToLod;
    private final LodBinding defaultEntityLod;
    private final LodBinding missileLod;
    private final double entityNearMaxDepthM;
    private final double entityMidMaxDepthM;
    private final double missileNearMaxDepthM;
    private final double missileMidMaxDepthM;
    private final boolean usingFallbackManifest;
    private final String sourcePath;

    private AssetManager(
            Map<String, AssetSpec> assetsById,
            Map<String, LodBinding> entityCategoryToLod,
            LodBinding defaultEntityLod,
            LodBinding missileLod,
            double entityNearMaxDepthM,
            double entityMidMaxDepthM,
            double missileNearMaxDepthM,
            double missileMidMaxDepthM,
            boolean usingFallbackManifest,
            String sourcePath) {
        this.assetsById = assetsById;
        this.entityCategoryToLod = entityCategoryToLod;
        this.defaultEntityLod = defaultEntityLod;
        this.missileLod = missileLod;
        this.entityNearMaxDepthM = entityNearMaxDepthM;
        this.entityMidMaxDepthM = entityMidMaxDepthM;
        this.missileNearMaxDepthM = missileNearMaxDepthM;
        this.missileMidMaxDepthM = missileMidMaxDepthM;
        this.usingFallbackManifest = usingFallbackManifest;
        this.sourcePath = sourcePath;
    }

    public static AssetManager loadDefaultOrFallback() {
        Path path = Path.of(DEFAULT_MANIFEST_PATH);
        if (Files.isRegularFile(path)) {
            try {
                return load(path);
            } catch (Exception ignored) {
                // Keep viewer alive even if manifest is malformed.
            }
        }
        return fallbackOnly();
    }

    public static AssetManager load(Path manifestPath) throws IOException {
        Properties properties = new Properties();
        try (InputStream in = Files.newInputStream(manifestPath)) {
            properties.load(in);
        }

        Map<String, AssetSpec> assetsById = new HashMap<>();
        assetsById.put(BUILTIN_ENTITY_ASSET_ID, builtinEntityAsset());
        assetsById.put(BUILTIN_MISSILE_ASSET_ID, builtinMissileAsset());

        Set<String> dynamicAssetIds = scanAssetIds(properties);
        Path manifestDir = manifestPath.getParent();
        for (String assetId : dynamicAssetIds) {
            assetsById.put(assetId, parseAsset(properties, assetId, manifestDir));
        }

        Map<String, LodBinding> entityCategoryToLod = parseEntityCategoryLods(properties);
        LodBinding defaultEntityLod = entityCategoryToLod.getOrDefault("default", BUILTIN_ENTITY_LOD);
        LodBinding missileLod = parseMissileLod(properties);

        double entityNearMaxDepthM = parsePositiveDouble(properties.getProperty("lod.entity.near_max_depth_m"), 90_000.0);
        double entityMidMaxDepthM = parsePositiveDouble(properties.getProperty("lod.entity.mid_max_depth_m"), 220_000.0);
        if (entityMidMaxDepthM <= entityNearMaxDepthM + 1.0) {
            entityMidMaxDepthM = entityNearMaxDepthM + 1.0;
        }
        double missileNearMaxDepthM = parsePositiveDouble(properties.getProperty("lod.missile.near_max_depth_m"), 70_000.0);
        double missileMidMaxDepthM = parsePositiveDouble(properties.getProperty("lod.missile.mid_max_depth_m"), 180_000.0);
        if (missileMidMaxDepthM <= missileNearMaxDepthM + 1.0) {
            missileMidMaxDepthM = missileNearMaxDepthM + 1.0;
        }

        return new AssetManager(
                assetsById,
                entityCategoryToLod,
                defaultEntityLod,
                missileLod,
                entityNearMaxDepthM,
                entityMidMaxDepthM,
                missileNearMaxDepthM,
                missileMidMaxDepthM,
                false,
                manifestPath.toString());
    }

    public static AssetManager fallbackOnly() {
        Map<String, AssetSpec> assetsById = new HashMap<>();
        assetsById.put(BUILTIN_ENTITY_ASSET_ID, builtinEntityAsset());
        assetsById.put(BUILTIN_MISSILE_ASSET_ID, builtinMissileAsset());
        Map<String, LodBinding> categoryToAssetId = new HashMap<>();
        categoryToAssetId.put("default", BUILTIN_ENTITY_LOD);
        return new AssetManager(
                assetsById,
                categoryToAssetId,
                BUILTIN_ENTITY_LOD,
                BUILTIN_MISSILE_LOD,
                90_000.0,
                220_000.0,
                70_000.0,
                180_000.0,
                true,
                "<fallback>");
    }

    public AssetSpec resolveEntityAsset(String category) {
        return resolveEntityAsset(category, 0.0);
    }

    public AssetSpec resolveEntityAsset(String category, double depthM) {
        String categoryKey = category == null ? "default" : category.trim().toLowerCase(Locale.ROOT);
        LodBinding binding = entityCategoryToLod.getOrDefault(categoryKey, defaultEntityLod);
        String assetId = binding.forTier(resolveTier(depthM, entityNearMaxDepthM, entityMidMaxDepthM));
        AssetSpec spec = resolveById(assetId);
        if (spec != null) {
            return spec;
        }
        return assetsById.get(BUILTIN_ENTITY_ASSET_ID);
    }

    public AssetSpec resolveMissileAsset() {
        return resolveMissileAsset(0.0);
    }

    public AssetSpec resolveMissileAsset(double depthM) {
        String assetId = missileLod.forTier(resolveTier(depthM, missileNearMaxDepthM, missileMidMaxDepthM));
        AssetSpec spec = resolveById(assetId);
        if (spec != null) {
            return spec;
        }
        return assetsById.get(BUILTIN_MISSILE_ASSET_ID);
    }

    public boolean usingFallbackManifest() {
        return usingFallbackManifest;
    }

    public String sourcePath() {
        return sourcePath;
    }

    public List<String> assetIds() {
        List<String> out = new ArrayList<>(assetsById.keySet());
        out.sort(String::compareTo);
        return out;
    }

    private AssetSpec resolveById(String assetId) {
        if (assetId == null || assetId.isBlank()) {
            return null;
        }
        return assetsById.get(assetId);
    }

    private static Set<String> scanAssetIds(Properties properties) {
        Set<String> ids = new TreeSet<>();
        for (String key : properties.stringPropertyNames()) {
            if (!key.startsWith("asset.")) {
                continue;
            }
            String suffix = key.substring("asset.".length());
            int dot = suffix.indexOf('.');
            if (dot <= 0) {
                continue;
            }
            ids.add(suffix.substring(0, dot));
        }
        return ids;
    }

    private static Map<String, LodBinding> parseEntityCategoryLods(Properties properties) {
        Map<String, MutableLod> mutable = new HashMap<>();
        for (String key : properties.stringPropertyNames()) {
            if (!key.startsWith("entity_category.")) {
                continue;
            }
            String suffix = key.substring("entity_category.".length()).trim().toLowerCase(Locale.ROOT);
            String value = normalizeAssetId(properties.getProperty(key), null);
            if (suffix.isEmpty() || value == null) {
                continue;
            }
            int dot = suffix.indexOf('.');
            if (dot > 0) {
                String category = suffix.substring(0, dot);
                String tier = suffix.substring(dot + 1);
                MutableLod lod = mutable.computeIfAbsent(category, ignored -> new MutableLod());
                lod.applyTier(tier, value);
            } else {
                MutableLod lod = mutable.computeIfAbsent(suffix, ignored -> new MutableLod());
                lod.applySingle(value);
            }
        }

        MutableLod defaultMutable = mutable.getOrDefault("default", new MutableLod());
        LodBinding defaultBinding = defaultMutable.toBinding(BUILTIN_ENTITY_LOD);
        Map<String, LodBinding> out = new HashMap<>();
        out.put("default", defaultBinding);
        for (Map.Entry<String, MutableLod> e : mutable.entrySet()) {
            out.put(e.getKey(), e.getValue().toBinding(defaultBinding));
        }
        return out;
    }

    private static LodBinding parseMissileLod(Properties properties) {
        MutableLod missile = new MutableLod();
        missile.applySingle(normalizeAssetId(properties.getProperty("missile_asset.default"), null));
        missile.applyTier("near", normalizeAssetId(properties.getProperty("missile_asset.near"), null));
        missile.applyTier("mid", normalizeAssetId(properties.getProperty("missile_asset.mid"), null));
        missile.applyTier("far", normalizeAssetId(properties.getProperty("missile_asset.far"), null));
        return missile.toBinding(BUILTIN_MISSILE_LOD);
    }

    private static LodTier resolveTier(double depthM, double nearMaxDepthM, double midMaxDepthM) {
        double d = Math.max(0.0, depthM);
        if (d <= nearMaxDepthM) {
            return LodTier.NEAR;
        }
        if (d <= midMaxDepthM) {
            return LodTier.MID;
        }
        return LodTier.FAR;
    }

    private static AssetSpec parseAsset(Properties properties, String assetId) {
        return parseAsset(properties, assetId, null);
    }

    private static AssetSpec parseAsset(Properties properties, String assetId, Path manifestDir) {
        String prefix = "asset." + assetId + ".";
        String shape = properties.getProperty(prefix + "shape", "polygon").trim().toLowerCase(Locale.ROOT);
        double sizeM = parseDouble(properties.getProperty(prefix + "size_m"), 850.0);
        if (sizeM < 10.0) {
            sizeM = 10.0;
        }
        int[] rgb = parseRgb(properties.getProperty(prefix + "color_rgb"), new int[] {200, 210, 220});
        double roughness = clamp01(parseDouble(properties.getProperty(prefix + "material_roughness"), 0.62));
        double metallic = clamp01(parseDouble(properties.getProperty(prefix + "material_metallic"), 0.18));
        MeshData meshData = parseMeshData(manifestDir, properties.getProperty(prefix + "mesh_file"));
        List<Point2> points = parsePoints(properties.getProperty(prefix + "points"));
        if (points.size() < 3) {
            points = defaultPointsByShape(shape);
        }
        return new AssetSpec(
                assetId,
                shape,
                sizeM,
                rgb[0],
                rgb[1],
                rgb[2],
                List.copyOf(points),
                false,
                meshData,
                roughness,
                metallic);
    }

    private static MeshData parseMeshData(Path manifestDir, String meshFileRaw) {
        String meshFile = normalizeAssetId(meshFileRaw, null);
        if (meshFile == null) {
            return null;
        }
        Path path = manifestDir == null ? Path.of(meshFile).normalize() : manifestDir.resolve(meshFile).normalize();
        if (!Files.isRegularFile(path)) {
            return null;
        }
        List<Point3> vertices = new ArrayList<>();
        List<MeshFace> faces = new ArrayList<>();
        List<String> lines;
        try {
            lines = Files.readAllLines(path);
        } catch (IOException ex) {
            return null;
        }
        for (String raw : lines) {
            String line = stripComment(raw);
            if (line.isEmpty()) {
                continue;
            }
            if (line.startsWith("v ")) {
                String[] tokens = line.split("\\s+");
                if (tokens.length < 4) {
                    continue;
                }
                try {
                    double x = Double.parseDouble(tokens[1]);
                    double y = Double.parseDouble(tokens[2]);
                    double z = Double.parseDouble(tokens[3]);
                    vertices.add(new Point3(x, y, z));
                } catch (NumberFormatException ignored) {
                    // Ignore malformed vertex lines.
                }
                continue;
            }
            if (line.startsWith("f ")) {
                if (vertices.isEmpty()) {
                    continue;
                }
                String[] tokens = line.split("\\s+");
                List<Integer> idx = new ArrayList<>();
                for (int i = 1; i < tokens.length; i++) {
                    int parsed = parseFaceIndex(tokens[i], vertices.size());
                    if (parsed < 0) {
                        idx.clear();
                        break;
                    }
                    idx.add(parsed);
                }
                if (idx.size() >= 3) {
                    faces.add(new MeshFace(idx));
                }
            }
        }
        if (vertices.size() < 3 || faces.isEmpty()) {
            return null;
        }
        return new MeshData(vertices, faces, path.toString());
    }

    private static String stripComment(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        int hash = trimmed.indexOf('#');
        if (hash >= 0) {
            trimmed = trimmed.substring(0, hash).trim();
        }
        return trimmed;
    }

    private static int parseFaceIndex(String token, int vertexCount) {
        if (token == null || token.isBlank()) {
            return -1;
        }
        String t = token.trim();
        boolean objStyle = t.contains("/");
        if (objStyle) {
            int slash = t.indexOf('/');
            t = t.substring(0, slash);
        }
        if (t.isBlank()) {
            return -1;
        }
        try {
            int index = Integer.parseInt(t);
            if (objStyle) {
                index -= 1;
            } else if (index >= vertexCount && index - 1 >= 0 && index - 1 < vertexCount) {
                // Accept 1-based fallback for plain integer faces if needed.
                index -= 1;
            }
            if (index < 0 || index >= vertexCount) {
                return -1;
            }
            return index;
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    private static int[] parseRgb(String raw, int[] fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String[] parts = raw.split(",");
        if (parts.length != 3) {
            return fallback;
        }
        int[] out = new int[3];
        for (int i = 0; i < 3; i++) {
            try {
                int v = Integer.parseInt(parts[i].trim());
                out[i] = Math.max(0, Math.min(255, v));
            } catch (NumberFormatException ex) {
                return fallback;
            }
        }
        return out;
    }

    private static List<Point2> parsePoints(String raw) {
        List<Point2> points = new ArrayList<>();
        if (raw == null || raw.isBlank()) {
            return points;
        }
        String[] chunks = raw.split(";");
        for (String chunk : chunks) {
            String c = chunk.trim();
            if (c.isEmpty()) {
                continue;
            }
            String[] xy = c.split(",");
            if (xy.length != 2) {
                continue;
            }
            try {
                points.add(new Point2(Double.parseDouble(xy[0].trim()), Double.parseDouble(xy[1].trim())));
            } catch (NumberFormatException ignored) {
                // Ignore malformed vertex.
            }
        }
        return points;
    }

    private static List<Point2> defaultPointsByShape(String shape) {
        if ("diamond".equals(shape)) {
            return List.of(
                    new Point2(1.0, 0.0),
                    new Point2(0.0, 0.65),
                    new Point2(-1.0, 0.0),
                    new Point2(0.0, -0.65));
        }
        if ("delta".equals(shape)) {
            return List.of(
                    new Point2(1.0, 0.0),
                    new Point2(-0.75, 0.8),
                    new Point2(-0.5, 0.0),
                    new Point2(-0.75, -0.8));
        }
        return List.of(
                new Point2(1.0, 0.0),
                new Point2(-0.7, 0.45),
                new Point2(-0.2, 0.0),
                new Point2(-0.7, -0.45));
    }

    private static double parseDouble(String raw, double fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Double.parseDouble(raw.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static double parsePositiveDouble(String raw, double fallback) {
        double parsed = parseDouble(raw, fallback);
        if (parsed <= 1.0) {
            return fallback;
        }
        return parsed;
    }

    private static double clamp01(double value) {
        if (value < 0.0) {
            return 0.0;
        }
        if (value > 1.0) {
            return 1.0;
        }
        return value;
    }

    private static String normalizeAssetId(String value, String fallback) {
        if (value == null) {
            return fallback;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return fallback;
        }
        return trimmed;
    }

    private static AssetSpec builtinEntityAsset() {
        return new AssetSpec(
                BUILTIN_ENTITY_ASSET_ID,
                "polygon",
                900.0,
                190,
                205,
                225,
                List.of(
                        new Point2(1.0, 0.0),
                        new Point2(-0.7, 0.45),
                        new Point2(-0.25, 0.0),
                        new Point2(-0.7, -0.45)),
                true,
                null,
                0.70,
                0.05);
    }

    private static AssetSpec builtinMissileAsset() {
        return new AssetSpec(
                BUILTIN_MISSILE_ASSET_ID,
                "diamond",
                320.0,
                230,
                220,
                160,
                List.of(
                        new Point2(1.0, 0.0),
                        new Point2(0.0, 0.55),
                        new Point2(-1.0, 0.0),
                        new Point2(0.0, -0.55)),
                true,
                null,
                0.45,
                0.10);
    }
}
