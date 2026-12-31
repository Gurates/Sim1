package rsim2.telemetry;

import com.sun.management.OperatingSystemMXBean;

import java.lang.management.ManagementFactory;

/** Samples CPU, GPU and memory usage once a second on its own thread. */
public final class SystemMonitor {
    private static final long INTERVAL_MS = 1000;

    /** Percentages are 0-100, or -1 when unknown. Memory is in bytes. */
    public record Usage(double cpu, double appCpu, double gpu, double appGpu,
                        long memoryUsed, long memoryTotal, long appMemory) {
        public static final Usage UNKNOWN = new Usage(-1, -1, -1, -1, 0, 0, 0);
    }

    private volatile Usage usage = Usage.UNKNOWN;

    public Usage usage() {
        return usage;
    }

    public void start() {
        Thread thread = new Thread(this::run, "system-monitor");
        thread.setDaemon(true);
        thread.start();
    }

    private void run() {
        if (!(ManagementFactory.getOperatingSystemMXBean() instanceof OperatingSystemMXBean system)) return;
        GpuCounter gpu = GpuCounter.open();
        // Usage is measured between two reads, so the first one is not valid.
        system.getCpuLoad();
        system.getProcessCpuLoad();
        while (true) {
            try {
                Thread.sleep(INTERVAL_MS);
            } catch (InterruptedException stopped) {
                return;
            }
            GpuCounter.Load load = gpu == null ? GpuCounter.Load.UNKNOWN : gpu.sample();
            long total = system.getTotalMemorySize();
            usage = new Usage(percent(system.getCpuLoad(), usage.cpu()),
                    percent(system.getProcessCpuLoad(), usage.appCpu()),
                    load.total(), load.app(),
                    total - system.getFreeMemorySize(), total, system.getCommittedVirtualMemorySize());
        }
    }

    // Java sometimes misses a reading, so the previous one stays.
    private static double percent(double load, double previous) {
        return load >= 0 ? load * 100 : previous;
    }
}
