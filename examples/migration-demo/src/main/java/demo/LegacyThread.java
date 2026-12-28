package demo;

public class LegacyThread {
    public static long workerId() {
        return Thread.currentThread().getId();
    }
    public static void main(String[] args) {
        if (workerId() <= 0) throw new IllegalStateException("Invalid thread ID");
        System.out.println("Thread identity check passed");
    }
}
