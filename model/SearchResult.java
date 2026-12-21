package model;

import java.awt.Point;
import java.util.*;

public class SearchResult {
    public List<Point> path = new ArrayList<>();     // Danh sách các tọa độ trên đường đi tìm được
    public Set<Point> visited = new HashSet<>();     // Tập hợp các ô thuật toán đã duyệt qua
    public int totalCost = -1;                       // Tổng chi phí đường đi (-1 nghĩa là không tìm thấy đường)
    public int cellsExpanded = 0;                    // Số lượng ô đã mở rộng/xét duyệt
    public double timeMs = 0;                        // Thời gian thực thi thuật toán (mili-giây)
}
