package model;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Named map landmark (such as a university campus) with an associated
 * logo asset in {@code assets/} and a walkable road access coordinate.
 */
public class Landmark {

    private static final Map<String, BufferedImage> LOGO_CACHE = new HashMap<>();

    public final String id;
    public final String name;
    public final String logoAssetPath;
    public final int col;
    public final int row;
    public final int roadCol;
    public final int roadRow;
    public final BufferedImage logoImage;

    public Landmark(
            String id,
            String name,
            String logoAssetPath,
            int col,
            int row,
            int roadCol,
            int roadRow,
            BufferedImage logoImage) {
        this.id = id;
        this.name = name;
        this.logoAssetPath = logoAssetPath;
        this.col = col;
        this.row = row;
        this.roadCol = roadCol;
        this.roadRow = roadRow;
        this.logoImage = logoImage;
    }

    @Override
    public String toString() {
        return name;
    }

    public static List<Landmark> loadFromCsv(GridMap map, String relativeCsvPath) {
        List<Landmark> result = new ArrayList<>();
        try (BufferedReader reader = openUtf8Reader(relativeCsvPath)) {
            if (reader == null) {
                return result;
            }
            String line;
            boolean firstLine = true;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) continue;
                if (firstLine && trimmed.toLowerCase(Locale.ROOT).startsWith("id,")) {
                    firstLine = false;
                    continue;
                }
                firstLine = false;
                String[] parts = trimmed.split(",");
                if (parts.length < 7) continue;

                String id = parts[0].trim();
                String name = parts[1].trim();
                String rawLogo = parts[2].trim();
                int col = clamp(Integer.parseInt(parts[3].trim()), 0, map.cols - 1);
                int row = clamp(Integer.parseInt(parts[4].trim()), 0, map.rows - 1);
                int rawRoadCol = clamp(Integer.parseInt(parts[5].trim()), 0, map.cols - 1);
                int rawRoadRow = clamp(Integer.parseInt(parts[6].trim()), 0, map.rows - 1);

                int[] snapped = map.findNearestWalkable(rawRoadRow, rawRoadCol, true);
                String assetPath = resolveLogoAssetPath(id, rawLogo);
                BufferedImage img = loadPreScaledLogo(assetPath);

                result.add(new Landmark(
                        id,
                        name,
                        assetPath,
                        col,
                        row,
                        snapped[1],
                        snapped[0],
                        img));
            }
        } catch (Exception e) {
            System.err.println("Could not load landmarks from " + relativeCsvPath + ": " + e.getMessage());
        }
        return result;
    }

    private static int clamp(int val, int min, int max) {
        return Math.max(min, Math.min(max, val));
    }

    private static String resolveLogoAssetPath(String id, String rawLogo) {
        String key = id.toUpperCase(Locale.ROOT);
        String mapped = switch (key) {
            case "HCMIU", "IU" -> "assets/iu.png";
            case "UIT" -> "assets/uit.png";
            case "HCMUS", "US" -> "assets/us.png";
            case "HCMUT", "UT" -> "assets/ut.png";
            case "HCMUSSH", "USSH" -> "assets/ussh.png";
            case "UEL" -> "assets/uel.png";
            default -> rawLogo.startsWith("assets/") ? rawLogo : "assets/" + rawLogo;
        };
        if (findExistingFile(mapped) != null) {
            return mapped;
        }
        String fallback = rawLogo.startsWith("assets/") ? rawLogo : "assets/" + rawLogo;
        return fallback;
    }

    private static BufferedImage loadPreScaledLogo(String assetPath) {
        if (LOGO_CACHE.containsKey(assetPath)) {
            return LOGO_CACHE.get(assetPath);
        }
        BufferedImage raw = null;
        File f = findExistingFile(assetPath);
        if (f != null) {
            try {
                raw = ImageIO.read(f);
            } catch (IOException ignored) {
            }
        }
        if (raw == null) {
            try {
                var url = Landmark.class.getClassLoader().getResource(assetPath);
                if (url != null) {
                    raw = ImageIO.read(url);
                }
            } catch (IOException ignored) {
            }
        }
        if (raw == null) {
            LOGO_CACHE.put(assetPath, null);
            return null;
        }

        // Pre-scale high-res logo down to max 128px while preserving aspect ratio for crisp 60 FPS drawing
        int maxDim = 128;
        int w = raw.getWidth();
        int h = raw.getHeight();
        if (w > maxDim || h > maxDim) {
            double scale = Math.min(maxDim / (double) w, maxDim / (double) h);
            int nw = Math.max(1, (int) Math.round(w * scale));
            int nh = Math.max(1, (int) Math.round(h * scale));
            BufferedImage scaled = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g2 = scaled.createGraphics();
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.drawImage(raw, 0, 0, nw, nh, null);
            g2.dispose();
            raw = scaled;
        }
        LOGO_CACHE.put(assetPath, raw);
        return raw;
    }

    static File findExistingFile(String path) {
        String[] candidates = {path, "../" + path, "map-scan/" + path};
        for (String c : candidates) {
            File f = new File(c);
            if (f.exists() && f.isFile()) {
                return f;
            }
        }
        return null;
    }

    static BufferedReader openUtf8Reader(String path) throws IOException {
        File f = findExistingFile(path);
        if (f != null) {
            return new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8));
        }
        InputStream in = Landmark.class.getClassLoader().getResourceAsStream(path);
        if (in != null) {
            return new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return null;
    }
}
