package model;

import javax.imageio.ImageIO;
import java.awt.*;
import java.io.File;
import java.io.IOException;

public enum Terrain {
    
    GRASS(1, new Color(216, 243, 220), "Grass (Cost: 1)", "assets/grass.png"),
    WATER(4, new Color(144, 224, 239), "Water (Cost: 4)", "assets/water.png"),
    STONE(-1, new Color(52, 58, 64), "Stone (Blocked)", "assets/stone.png");

    public final int cost;
    public final Color color;
    public final String label;
    public final Image image;

    Terrain(int cost, Color color, String label, String imagePath) {
        this.cost = cost;
        this.color = color;
        this.label = label;
        this.image = loadImage(imagePath);
    }

    private static Image loadImage(String path) {
        String[] candidates = {path, "../" + path, "map-scan/" + path};
        for (String candidate : candidates) {
            try {
                File file = new File(candidate);
                if (file.exists()) {
                    return ImageIO.read(file);
                }
            } catch (IOException e) {
                System.err.println("Could not load image: " + candidate);
            }
        }
        try {
            var url = Terrain.class.getClassLoader().getResource(path);
            if (url != null) {
                return ImageIO.read(url);
            }
        } catch (IOException ignored) {
        }
        return null;
    }
}