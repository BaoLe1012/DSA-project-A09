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
        try {
            File file = new File(path);
            if (file.exists()) {
                return ImageIO.read(file);
            }
        } catch (IOException e) {
            System.err.println("Could not load image: " + path);
        }
        return null;
    }
}