package com.bidglass.web;

import com.bidglass.concurrency.BidSimulator;
import com.bidglass.concurrency.RaceConditionDemo;
import com.bidglass.lab.*;
import com.bidglass.lab.LabModels.LabResult;
import com.bidglass.util.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class LabController {

    private final CollectionsLab collectionsLab;
    private final StringLab stringLab;
    private final IoLab ioLab;
    private final MemoryLab memoryLab;
    private final GcDiagnostics gcDiagnostics;
    private final RaceConditionDemo raceConditionDemo;
    private final BidSimulator bidSimulator;

    public LabController(CollectionsLab collectionsLab,
                         StringLab stringLab,
                         IoLab ioLab,
                         MemoryLab memoryLab,
                         GcDiagnostics gcDiagnostics,
                         RaceConditionDemo raceConditionDemo,
                         BidSimulator bidSimulator) {
        this.collectionsLab = collectionsLab;
        this.stringLab = stringLab;
        this.ioLab = ioLab;
        this.memoryLab = memoryLab;
        this.gcDiagnostics = gcDiagnostics;
        this.raceConditionDemo = raceConditionDemo;
        this.bidSimulator = bidSimulator;
    }

    @GetMapping("/diagnostics")
    public ApiResponse<Map<String, Object>> diagnostics(@RequestParam(defaultValue = "false") boolean gc) {
        return ApiResponse.ok(gcDiagnostics.snapshot(gc));
    }

    @PostMapping("/lab/collections")
    public ApiResponse<LabResult> collections(@RequestParam(defaultValue = "10000") int n) {
        return ApiResponse.ok(collectionsLab.run(n));
    }

    @PostMapping("/lab/strings")
    public ApiResponse<LabResult> strings(@RequestParam(defaultValue = "5000") int n) {
        return ApiResponse.ok(stringLab.run(n));
    }

    @PostMapping("/lab/io")
    public ApiResponse<LabResult> io(@RequestParam(defaultValue = "131072") int bytes) throws IOException {
        return ApiResponse.ok(ioLab.run(bytes));
    }

    @PostMapping("/lab/memory")
    public ApiResponse<LabResult> memory(@RequestParam(defaultValue = "200000") int n) {
        return ApiResponse.ok(memoryLab.run(n));
    }

    @PostMapping("/lab/race")
    public ApiResponse<LabResult> race(
            @RequestParam(defaultValue = "16") int threads,
            @RequestParam(defaultValue = "10000") int increments
    ) throws InterruptedException {
        return ApiResponse.ok(raceConditionDemo.run(threads, increments));
    }

    @PostMapping("/lab/simulate")
    public ApiResponse<LabResult> simulate(@RequestParam(defaultValue = "12") int bots) throws InterruptedException {
        return ApiResponse.ok(bidSimulator.simulate(bots));
    }
}
