package rsim2.telemetry;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SystemMonitorTest {
    private static final Map<String, Double> ENGINES = Map.of(
            "pid_10_luid_0x0_0x1_phys_0_eng_0_engtype_3D", 20.0,
            "pid_11_luid_0x0_0x1_phys_0_eng_0_engtype_3D", 15.0,
            "pid_10_luid_0x0_0x1_phys_0_eng_1_engtype_Copy", 30.0,
            "pid_1_luid_0x0_0x2_phys_0_eng_0_engtype_3D", 5.0);

    @Test void addsProcessesOnTheSameEngineAndTakesTheBusiest() {
        assertEquals(35.0, GpuCounter.busiestEngine(ENGINES, "pid_"), 1e-9);
    }

    @Test void appLoadCountsOnlyItsOwnProcess() {
        assertEquals(30.0, GpuCounter.busiestEngine(ENGINES, "pid_10_"), 1e-9);
        assertEquals(5.0, GpuCounter.busiestEngine(ENGINES, "pid_1_"), 1e-9);
        assertEquals(0.0, GpuCounter.busiestEngine(ENGINES, "pid_2_"), 1e-9);
    }

    @Test void loadNeverExceedsOneHundredPercent() {
        assertEquals(100.0, GpuCounter.busiestEngine(Map.of("pid_1_luid_a", 70.0, "pid_2_luid_a", 60.0), "pid_"), 1e-9);
    }

    @Test void samplesThisComputer() throws InterruptedException {
        SystemMonitor monitor = new SystemMonitor();
        monitor.start();
        for (int i = 0; i < 100 && monitor.usage().memoryTotal() == 0; i++) Thread.sleep(50);
        SystemMonitor.Usage usage = monitor.usage();
        assertTrue(usage.memoryTotal() > 0);
        assertTrue(usage.memoryUsed() > 0 && usage.memoryUsed() <= usage.memoryTotal());
        for (double percent : new double[]{usage.cpu(), usage.appCpu(), usage.gpu(), usage.appGpu()}) {
            assertTrue(percent == -1 || percent >= 0 && percent <= 100, "Out of range: " + percent);
        }
    }
}
