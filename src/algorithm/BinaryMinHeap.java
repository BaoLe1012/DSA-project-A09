package algorithm;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Generic binary min-heap.
 * This replaces java.util.PriorityQueue in the pathfinding algorithms.
 */
public class BinaryMinHeap<T> {
    private final List<T> heap = new ArrayList<>();
    private final Comparator<? super T> comparator;

    public BinaryMinHeap(Comparator<? super T> comparator) {
        if (comparator == null) throw new IllegalArgumentException("Comparator cannot be null.");
        this.comparator = comparator;
    }

    public boolean isEmpty() { return heap.isEmpty(); }
    public int size() { return heap.size(); }

    public void add(T value) {
        heap.add(value);
        siftUp(heap.size() - 1);
    }

    public T peek() {
        return heap.isEmpty() ? null : heap.get(0);
    }

    public T poll() {
        if (heap.isEmpty()) return null;
        T min = heap.get(0);
        T last = heap.remove(heap.size() - 1);
        if (!heap.isEmpty()) {
            heap.set(0, last);
            siftDown(0);
        }
        return min;
    }

    private void siftUp(int index) {
        while (index > 0) {
            int parent = (index - 1) / 2;
            if (comparator.compare(heap.get(index), heap.get(parent)) >= 0) break;
            swap(index, parent);
            index = parent;
        }
    }

    private void siftDown(int index) {
        while (true) {
            int left = index * 2 + 1;
            int right = left + 1;
            int smallest = index;

            if (left < heap.size() &&
                comparator.compare(heap.get(left), heap.get(smallest)) < 0) {
                smallest = left;
            }
            if (right < heap.size() &&
                comparator.compare(heap.get(right), heap.get(smallest)) < 0) {
                smallest = right;
            }
            if (smallest == index) return;
            swap(index, smallest);
            index = smallest;
        }
    }

    private void swap(int i, int j) {
        T temp = heap.get(i);
        heap.set(i, heap.get(j));
        heap.set(j, temp);
    }
}
