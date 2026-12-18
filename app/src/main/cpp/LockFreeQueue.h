#pragma once

#include <atomic>
#include <cstddef>
#include <cstdint>

/**
 * Bounded Lock-Free MPSC/MPMC Ring Buffer (Vyukov sequence-counter design).
 * Fully compliant with real-time audio-thread constraints:
 * - Zero heap allocation or deallocation
 * - Zero mutexes, condition variables, or blocking OS calls
 * - Safe for concurrent producers (UI thread + background sample loader thread)
 * - Wait-free/lock-free consumer pop in audio callback
 */
template <typename T, size_t Capacity = 1024>
class LockFreeQueue {
    static_assert((Capacity >= 2) && ((Capacity & (Capacity - 1)) == 0),
                  "Capacity must be a power of 2 >= 2");

public:
    LockFreeQueue() noexcept : head_(0), tail_(0) {
        for (size_t i = 0; i < Capacity; ++i) {
            buffer_[i].sequence.store(i, std::memory_order_relaxed);
        }
    }

    bool push(const T& item) noexcept {
        Cell* cell;
        size_t pos = tail_.load(std::memory_order_relaxed);
        for (;;) {
            cell = &buffer_[pos & (Capacity - 1)];
            size_t seq = cell->sequence.load(std::memory_order_acquire);
            intptr_t diff = static_cast<intptr_t>(seq) - static_cast<intptr_t>(pos);
            if (diff == 0) {
                if (tail_.compare_exchange_weak(pos, pos + 1, std::memory_order_relaxed)) {
                    break;
                }
            } else if (diff < 0) {
                // Queue is full
                return false;
            } else {
                pos = tail_.load(std::memory_order_relaxed);
            }
        }

        cell->data = item;
        cell->sequence.store(pos + 1, std::memory_order_release);
        return true;
    }

    bool pop(T& item) noexcept {
        Cell* cell;
        size_t pos = head_.load(std::memory_order_relaxed);
        for (;;) {
            cell = &buffer_[pos & (Capacity - 1)];
            size_t seq = cell->sequence.load(std::memory_order_acquire);
            intptr_t diff = static_cast<intptr_t>(seq) - static_cast<intptr_t>(pos + 1);
            if (diff == 0) {
                if (head_.compare_exchange_weak(pos, pos + 1, std::memory_order_relaxed)) {
                    break;
                }
            } else if (diff < 0) {
                // Queue is empty
                return false;
            } else {
                pos = head_.load(std::memory_order_relaxed);
            }
        }

        item = cell->data;
        cell->sequence.store(pos + Capacity, std::memory_order_release);
        return true;
    }

    bool isEmpty() const noexcept {
        const size_t head = head_.load(std::memory_order_relaxed);
        const size_t tail = tail_.load(std::memory_order_relaxed);
        return head == tail;
    }

    size_t size() const noexcept {
        const size_t head = head_.load(std::memory_order_relaxed);
        const size_t tail = tail_.load(std::memory_order_relaxed);
        return (tail >= head) ? (tail - head) : 0;
    }

private:
    struct Cell {
        std::atomic<size_t> sequence;
        T data;
    };

    Cell buffer_[Capacity];
    // Align atomic indices to 64-byte cache lines to eliminate false sharing
    alignas(64) std::atomic<size_t> head_;
    alignas(64) std::atomic<size_t> tail_;
};
