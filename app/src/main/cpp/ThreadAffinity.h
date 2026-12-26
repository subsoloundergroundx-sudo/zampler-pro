#pragma once

#include <cstdint>
#include <cstddef>
#include <cstdio>
#include <cstring>
#include <algorithm>
#include <array>

#if defined(__linux__) || defined(__ANDROID__)
#ifndef _GNU_SOURCE
#define _GNU_SOURCE
#endif
#include <sched.h>
#include <unistd.h>
#include <sys/syscall.h>
#endif

namespace zampler {

constexpr size_t MAX_CPU_CORES = 32;

struct CpuTopology {
    int32_t totalCores{0};
    int32_t bigCoreCount{0};
    int32_t littleCoreCount{0};
    int32_t bigCoreIds[MAX_CPU_CORES]{};
    int32_t littleCoreIds[MAX_CPU_CORES]{};
    uint64_t bigMaxFreqKHz{0};
    uint64_t littleMaxFreqKHz{0};
    bool hasHeterogeneousCores{false};
    bool detected{false};
};

inline uint64_t readCpuMaxFreqKHz(int32_t coreId) noexcept {
#if defined(__linux__) || defined(__ANDROID__)
    char path[128];
    std::snprintf(path, sizeof(path),
                  "/sys/devices/system/cpu/cpu%d/cpufreq/cpuinfo_max_freq", coreId);
    FILE* f = std::fopen(path, "r");
    if (!f) return 0;
    unsigned long long freq = 0;
    const int parsed = std::fscanf(f, "%llu", &freq);
    std::fclose(f);
    return (parsed == 1) ? static_cast<uint64_t>(freq) : 0;
#else
    (void)coreId;
    return 0;
#endif
}

/**
 * Discovers CPU big/little core topology via sysfs without heap allocation.
 * Safe on devices where cpufreq files are restricted or homogeneous.
 */
inline CpuTopology detectCpuTopology() noexcept {
    CpuTopology topo{};
#if defined(__linux__) || defined(__ANDROID__)
    long configured = sysconf(_SC_NPROCESSORS_CONF);
    if (configured <= 0) configured = sysconf(_SC_NPROCESSORS_ONLN);
    if (configured <= 0) configured = 1;
    topo.totalCores = static_cast<int32_t>(std::min<long>(configured, static_cast<long>(MAX_CPU_CORES)));

    uint64_t freqs[MAX_CPU_CORES]{};
    uint64_t minFreq = UINT64_MAX;
    uint64_t maxFreq = 0;
    int32_t validFreqCount = 0;

    for (int32_t c = 0; c < topo.totalCores; ++c) {
        const uint64_t f = readCpuMaxFreqKHz(c);
        freqs[c] = f;
        if (f > 0) {
            minFreq = std::min(minFreq, f);
            maxFreq = std::max(maxFreq, f);
            validFreqCount++;
        }
    }

    if (validFreqCount >= 2 && maxFreq > minFreq && (maxFreq - minFreq) >= (minFreq / 8)) {
        // Split at midpoint between lowest and highest max frequencies so both
        // Performance (big) and Prime cores belong to the high-perf cluster.
        const uint64_t threshold = minFreq + ((maxFreq - minFreq) / 2);
        topo.bigMaxFreqKHz = maxFreq;
        topo.littleMaxFreqKHz = minFreq;
        for (int32_t c = 0; c < topo.totalCores; ++c) {
            if (freqs[c] >= threshold || freqs[c] == 0) {
                topo.bigCoreIds[topo.bigCoreCount++] = c;
            } else {
                topo.littleCoreIds[topo.littleCoreCount++] = c;
            }
        }
        topo.hasHeterogeneousCores = (topo.bigCoreCount > 0 && topo.littleCoreCount > 0);
    }

    if (!topo.hasHeterogeneousCores) {
        // Graceful fallback: expose all cores in both sets so sched_setaffinity never isolates to 0 cores.
        topo.bigCoreCount = 0;
        topo.littleCoreCount = 0;
        for (int32_t c = 0; c < topo.totalCores; ++c) {
            topo.bigCoreIds[topo.bigCoreCount++] = c;
            topo.littleCoreIds[topo.littleCoreCount++] = c;
        }
        topo.bigMaxFreqKHz = maxFreq;
        topo.littleMaxFreqKHz = (minFreq == UINT64_MAX) ? 0 : minFreq;
    }
#else
    topo.totalCores = 1;
    topo.bigCoreCount = 1;
    topo.littleCoreCount = 1;
    topo.bigCoreIds[0] = 0;
    topo.littleCoreIds[0] = 0;
#endif
    topo.detected = true;
    return topo;
}

inline bool pinCurrentThreadToCores(const int32_t* coreIds, int32_t coreCount) noexcept {
#if defined(__linux__) || defined(__ANDROID__)
    if (!coreIds || coreCount <= 0) return false;
    cpu_set_t cpuset;
    CPU_ZERO(&cpuset);
    int32_t added = 0;
    for (int32_t i = 0; i < coreCount; ++i) {
        const int32_t cid = coreIds[i];
        if (cid >= 0 && cid < CPU_SETSIZE) {
            CPU_SET(cid, &cpuset);
            added++;
        }
    }
    if (added == 0) return false;
    const pid_t tid = static_cast<pid_t>(syscall(SYS_gettid));
    return sched_setaffinity(tid, sizeof(cpu_set_t), &cpuset) == 0;
#else
    (void)coreIds;
    (void)coreCount;
    return false;
#endif
}

/**
 * Pins the calling real-time audio callback thread to performance ("big") cores.
 * Must be called once at thread startup — never inside per-block DSP loops.
 */
inline bool pinCurrentThreadToPerformanceCores(const CpuTopology& topo) noexcept {
    if (!topo.detected || !topo.hasHeterogeneousCores || topo.bigCoreCount <= 0) {
        return false; // Leave OS scheduler unconstrained on homogeneous / restricted devices.
    }
    return pinCurrentThreadToCores(topo.bigCoreIds, topo.bigCoreCount);
}

/**
 * Biases a background worker thread (e.g. Smart BPM vocal analysis, decoding) to
 * efficiency ("little") cores so it never steals cycles from the audio DSP callback.
 */
inline bool pinCurrentThreadToEfficiencyCores(const CpuTopology& topo) noexcept {
    if (!topo.detected || !topo.hasHeterogeneousCores || topo.littleCoreCount <= 0) {
        return false;
    }
    return pinCurrentThreadToCores(topo.littleCoreIds, topo.littleCoreCount);
}

inline void formatTopologySummary(const CpuTopology& topo, char* outBuf, size_t outCap) noexcept {
    if (!outBuf || outCap == 0) return;
    if (!topo.detected) {
        std::snprintf(outBuf, outCap, "CPU topology: undetected");
        return;
    }
    if (topo.hasHeterogeneousCores) {
        std::snprintf(
            outBuf, outCap,
            "CPU %d cores (%d big @%lluMHz, %d little @%lluMHz)",
            topo.totalCores,
            topo.bigCoreCount,
            static_cast<unsigned long long>(topo.bigMaxFreqKHz / 1000ULL),
            topo.littleCoreCount,
            static_cast<unsigned long long>(topo.littleMaxFreqKHz / 1000ULL)
        );
    } else {
        std::snprintf(
            outBuf, outCap,
            "CPU %d homogeneous/unrestricted cores",
            topo.totalCores
        );
    }
}

} // namespace zampler
