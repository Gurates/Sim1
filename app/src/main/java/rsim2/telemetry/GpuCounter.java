package rsim2.telemetry;

import org.lwjgl.PointerBuffer;
import org.lwjgl.system.APIUtil;
import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.Platform;
import org.lwjgl.system.SharedLibrary;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Map;

/** Reads the same GPU engine counters as the Windows Task Manager. */
final class GpuCounter {
    private static final String COUNTER = "\\GPU Engine(*)\\Utilization Percentage";
    private static final int PDH_FMT_DOUBLE = 0x200;
    private static final int PDH_MORE_DATA = 0x800007D2;
    // PDH_FMT_COUNTERVALUE_ITEM_W: name pointer, status, double value.
    private static final int ITEM_SIZE = 24;
    private static final int ITEM_STATUS = 8;
    private static final int ITEM_VALUE = 16;

    record Load(double total, double app) {
        static final Load UNKNOWN = new Load(-1, -1);
    }

    private final long query;
    private final long counter;
    private final long collect;
    private final long readArray;
    private final String appPrefix = "pid_" + ProcessHandle.current().pid() + "_";

    private GpuCounter(long query, long counter, long collect, long readArray) {
        this.query = query;
        this.counter = counter;
        this.collect = collect;
        this.readArray = readArray;
    }

    /** Returns null where the counters are not available. */
    static GpuCounter open() {
        if (Platform.get() != Platform.WINDOWS || !Platform.getArchitecture().name().endsWith("64")) return null;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            SharedLibrary pdh = APIUtil.apiCreateLibrary("pdh");
            PointerBuffer handle = stack.mallocPointer(1);
            if (JNI.callPPPI(0L, 0L, MemoryUtil.memAddress(handle), function(pdh, "PdhOpenQueryW")) != 0) return null;
            long query = handle.get(0);
            if (JNI.callPPPPI(query, MemoryUtil.memAddress(stack.UTF16(COUNTER)), 0L, MemoryUtil.memAddress(handle),
                    function(pdh, "PdhAddEnglishCounterW")) != 0) {
                JNI.callPI(query, function(pdh, "PdhCloseQuery"));
                return null;
            }
            GpuCounter gpu = new GpuCounter(query, handle.get(0), function(pdh, "PdhCollectQueryData"),
                    function(pdh, "PdhGetFormattedCounterArrayW"));
            JNI.callPI(query, gpu.collect);
            return gpu;
        } catch (UnsatisfiedLinkError | IllegalStateException missing) {
            return null;
        }
    }

    private static long function(SharedLibrary library, String name) {
        long address = library.getFunctionAddress(name);
        if (address == 0) throw new IllegalStateException("Missing function " + name);
        return address;
    }

    Load sample() {
        if (JNI.callPI(query, collect) != 0) return Load.UNKNOWN;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer size = stack.ints(0);
            IntBuffer count = stack.ints(0);
            if (read(size, count, 0L) != PDH_MORE_DATA) return Load.UNKNOWN;
            ByteBuffer items = MemoryUtil.memAlloc(size.get(0));
            try {
                long address = MemoryUtil.memAddress(items);
                if (read(size, count, address) != 0) return Load.UNKNOWN;
                Map<String, Double> values = new HashMap<>();
                for (int i = 0; i < count.get(0); i++) {
                    long item = address + (long) i * ITEM_SIZE;
                    // 0 and 1 are the valid data states.
                    if ((MemoryUtil.memGetInt(item + ITEM_STATUS) & ~1) != 0) continue;
                    values.merge(MemoryUtil.memUTF16(MemoryUtil.memGetAddress(item)),
                            MemoryUtil.memGetDouble(item + ITEM_VALUE), Double::sum);
                }
                return new Load(busiestEngine(values, "pid_"), busiestEngine(values, appPrefix));
            } finally {
                MemoryUtil.memFree(items);
            }
        }
    }

    private int read(IntBuffer size, IntBuffer count, long items) {
        return JNI.callPPPPI(counter, PDH_FMT_DOUBLE, MemoryUtil.memAddress(size), MemoryUtil.memAddress(count), items,
                readArray);
    }

    /** Adds up the processes on each engine and returns the busiest engine, as Task Manager does. */
    static double busiestEngine(Map<String, Double> values, String prefix) {
        Map<String, Double> engines = new HashMap<>();
        values.forEach((name, value) -> {
            int engine = name.indexOf("_luid_");
            if (engine >= 0 && name.startsWith(prefix)) engines.merge(name.substring(engine), value, Double::sum);
        });
        double busiest = engines.values().stream().mapToDouble(Double::doubleValue).max().orElse(0);
        return Math.min(100, busiest);
    }
}
