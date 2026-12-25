package model;

import java.awt.Point;
import java.util.*;

public class SearchResult {
    public List<Point> path = new ArrayList<>();            // Danh sách các tọa độ trên đường đi tìm được
    public Set<Point> visited = new LinkedHashSet<>();      // Tập hợp các ô thuật toán đã duyệt qua (Closed set)
    public List<Point> visitedOrder = new ArrayList<>();    // Thứ tự duyệt thực tế để diễn hoạt từng bước (Step-by-step)
    public Set<Point> considered = new LinkedHashSet<>();   // Tập hợp các ô đã đưa vào hàng đợi (Considered / Open frontier)
    public List<Point> frontier = new ArrayList<>();        // Các ô còn trong biên (Frontier) khi kết thúc
    public Map<Point, int[]> cellScores = new HashMap<>();  // Lưu [g, h, f] cho chế độ kiểm tra trực quan
    public int totalCost = -1;                              // Tổng chi phí đường đi (-1 nghĩa là không tìm thấy đường)
    public int cellsExpanded = 0;                           // Số lượng ô đã mở rộng/xét duyệt
    public int heapOps = 0;                                 // Số thao tác trên BinaryMinHeap (push + pop)
    public double timeMs = 0;                               // Thời gian thực thi thuật toán (mili-giây)

    public boolean hasPath() {
        return totalCost >= 0 && !path.isEmpty();
    }
}
