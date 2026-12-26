#pragma once

#include <array>
#include <cstddef>
#include <cstdint>

namespace zampler {

/**
 * Pre-allocated, cache-line aligned static memory pool with O(1) free-list.
 * Designed strictly for real-time audio threads:
 * - Zero malloc/free or dynamic allocation after construction
 * - Zero mutexes or blocking calls
 * - Single-thread ownership (audio callback thread)
 * - Fast O(1) acquire() / release() plus indexed traversal for active slots
 */
template <typename T, size_t Capacity>
class StaticMemoryPool {
    static_assert(Capacity > 0, "StaticMemoryPool Capacity must be > 0");

public:
    StaticMemoryPool() noexcept {
        reset();
    }

    StaticMemoryPool(const StaticMemoryPool&) = delete;
    StaticMemoryPool& operator=(const StaticMemoryPool&) = delete;

    void reset() noexcept {
        freeTop_ = Capacity;
        for (size_t i = 0; i < Capacity; ++i) {
            freeStack_[i] = Capacity - 1 - i; // Pop returns index 0 first for cache locality
            inUse_[i] = 0;
        }
        activeCount_ = 0;
    }

    /**
     * Acquires a slot index in O(1). Returns Capacity if pool is exhausted.
     */
    size_t acquireIndex() noexcept {
        if (freeTop_ == 0) return Capacity;
        const size_t idx = freeStack_[--freeTop_];
        inUse_[idx] = 1;
        activeCount_++;
        return idx;
    }

    /**
     * Acquires a pointer to a pooled object in O(1). Returns nullptr if exhausted.
     */
    T* acquire() noexcept {
        const size_t idx = acquireIndex();
        return (idx < Capacity) ? &storage_[idx] : nullptr;
    }

    /**
     * Releases a slot index back to the pool in O(1). Guards against double-release.
     */
    void releaseIndex(size_t idx) noexcept {
        if (idx >= Capacity || inUse_[idx] == 0) return;
        inUse_[idx] = 0;
        freeStack_[freeTop_++] = idx;
        if (activeCount_ > 0) activeCount_--;
    }

    /**
     * Releases a pooled pointer back to the pool in O(1).
     */
    void release(T* ptr) noexcept {
        if (!ptr) return;
        const T* base = storage_.data();
        if (ptr < base || ptr >= base + Capacity) return;
        releaseIndex(static_cast<size_t>(ptr - base));
    }

    bool isInUse(size_t idx) const noexcept {
        return idx < Capacity && inUse_[idx] != 0;
    }

    T& operator[](size_t idx) noexcept { return storage_[idx]; }
    const T& operator[](size_t idx) const noexcept { return storage_[idx]; }

    static constexpr size_t capacity() noexcept { return Capacity; }
    size_t activeCount() const noexcept { return activeCount_; }
    size_t freeCount() const noexcept { return freeTop_; }
    bool isEmpty() const noexcept { return activeCount_ == 0; }

private:
    alignas(64) std::array<T, Capacity> storage_{};
    alignas(64) std::array<size_t, Capacity> freeStack_{};
    alignas(64) std::array<uint8_t, Capacity> inUse_{};
    size_t freeTop_{Capacity};
    size_t activeCount_{0};
};

} // namespace zampler
