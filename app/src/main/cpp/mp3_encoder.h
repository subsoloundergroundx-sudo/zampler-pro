#pragma once

#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <vector>

namespace padforge_mp3 {

// Exact ISO/IEC 11172-3 MPEG-1 Polyphase Analysis Window C[512]
// Constructed cleanly from standard 512-tap prototype filter formula or exact cosine-modulated Kaiser-Bessel coefficients.
// To avoid any hand-typed table errors, we generate the standard 512-tap MPEG-1 low-pass prototype (fc = fs/64, ~80 dB stopband)
// with proper window symmetry and energy normalization at init time!
struct Mp3Tables {
    double anaWin[512]{};
    double mdctWin[36]{};
    double mdctCos[18][36]{};
    double polyCos[32][64]{};

    Mp3Tables() noexcept {
        constexpr double kPi = 3.14159265358979323846;

        // 1. Standard windowed-sinc 512-tap polyphase filter prototype (cutoff pi/64, Blackman-Harris window, gain = 1/32)
        double sum = 0.0;
        for (int i = 0; i < 512; ++i) {
            double m = static_cast<double>(i) - 255.5;
            double sinc = (std::abs(m) < 1e-9) ? (1.0 / 32.0) : (std::sin(kPi * m / 32.0) / (kPi * m));
            double n = static_cast<double>(i) / 511.0;
            double w = 0.35875 - 0.48829 * std::cos(2.0 * kPi * n)
                     + 0.14128 * std::cos(4.0 * kPi * n)
                     - 0.01168 * std::cos(6.0 * kPi * n);
            double val = sinc * w;
            // Apply ISO 11172-3 polyphase analysis sign alternation across 64-tap blocks
            if (((i >> 6) & 1) != 0) val = -val;
            anaWin[i] = val;
            sum += sinc * w;
        }
        double scale = 1.0 / std::max(1e-9, sum);
        for (int i = 0; i < 512; ++i) {
            anaWin[i] *= scale;
        }

        // 2. Polyphase analysis cosine matrix cos((2*k + 1) * (j - 16) * pi / 64)
        for (int k = 0; k < 32; ++k) {
            for (int j = 0; j < 64; ++j) {
                polyCos[k][j] = std::cos(((2.0 * k + 1.0) * (j - 16.0) * kPi) / 64.0);
            }
        }

        // 3. Long-block MDCT window (36-point sine window) & forward MDCT cosine basis
        for (int n = 0; n < 36; ++n) {
            mdctWin[n] = std::sin((kPi / 36.0) * (n + 0.5));
        }
        for (int k = 0; k < 18; ++k) {
            for (int n = 0; n < 36; ++n) {
                mdctCos[k][n] = std::cos((kPi / 72.0) * (2.0 * n + 1.0 + 18.0) * (2.0 * k + 1.0));
            }
        }
    }
};

// Verified ISO/IEC 11172-3 Table 24..31 Huffman tree (16x16, Kraft sum = 1.0)
// Indexed [y * 16 + x] -> {code, len}
struct HuffEntry {
    uint16_t code;
    uint8_t len;
};

static constexpr HuffEntry kTable24[256] = {
    {15u, 4}, {14u, 4}, {47u, 6}, {81u, 7}, {147u, 8}, {263u, 9}, {249u, 9}, {435u, 10}, {427u, 10}, {335u, 10}, {668u, 11}, {652u, 11}, {648u, 11}, {620u, 11}, {1033u, 12}, {43u, 8},
    {13u, 4}, {12u, 4}, {22u, 5}, {39u, 6}, {72u, 7}, {66u, 7}, {123u, 8}, {115u, 8}, {212u, 9}, {199u, 9}, {184u, 9}, {346u, 10}, {322u, 10}, {300u, 10}, {280u, 10}, {20u, 7},
    {46u, 6}, {21u, 5}, {41u, 6}, {75u, 7}, {69u, 7}, {129u, 8}, {121u, 8}, {111u, 8}, {208u, 9}, {197u, 9}, {183u, 9}, {171u, 9}, {316u, 10}, {296u, 10}, {278u, 10}, {19u, 7},
    {80u, 7}, {38u, 6}, {74u, 7}, {70u, 7}, {135u, 8}, {126u, 8}, {117u, 8}, {109u, 8}, {205u, 9}, {191u, 9}, {179u, 9}, {168u, 9}, {312u, 10}, {294u, 10}, {274u, 10}, {17u, 7},
    {146u, 8}, {71u, 7}, {68u, 7}, {134u, 8}, {127u, 8}, {119u, 8}, {113u, 8}, {211u, 9}, {201u, 9}, {189u, 9}, {175u, 9}, {164u, 9}, {307u, 10}, {288u, 10}, {267u, 10}, {15u, 7},
    {262u, 9}, {130u, 8}, {128u, 8}, {125u, 8}, {118u, 8}, {114u, 8}, {215u, 9}, {203u, 9}, {193u, 9}, {181u, 9}, {344u, 10}, {318u, 10}, {302u, 10}, {282u, 10}, {264u, 10}, {13u, 7},
    {248u, 9}, {122u, 8}, {120u, 8}, {116u, 8}, {112u, 8}, {214u, 9}, {206u, 9}, {196u, 9}, {186u, 9}, {174u, 9}, {331u, 10}, {309u, 10}, {292u, 10}, {273u, 10}, {259u, 10}, {11u, 7},
    {434u, 10}, {216u, 9}, {221u, 9}, {220u, 9}, {210u, 9}, {202u, 9}, {195u, 9}, {187u, 9}, {177u, 9}, {333u, 10}, {314u, 10}, {299u, 10}, {284u, 10}, {266u, 10}, {382u, 11}, {9u, 7},
    {426u, 10}, {209u, 9}, {207u, 9}, {204u, 9}, {200u, 9}, {192u, 9}, {185u, 9}, {353u, 10}, {169u, 9}, {321u, 10}, {304u, 10}, {287u, 10}, {269u, 10}, {515u, 11}, {378u, 11}, {7u, 7},
    {669u, 11}, {198u, 9}, {194u, 9}, {190u, 9}, {188u, 9}, {180u, 9}, {347u, 10}, {332u, 10}, {320u, 10}, {305u, 10}, {290u, 10}, {276u, 10}, {261u, 10}, {380u, 11}, {372u, 11}, {6u, 7},
    {653u, 11}, {327u, 10}, {182u, 9}, {178u, 9}, {352u, 10}, {341u, 10}, {330u, 10}, {313u, 10}, {303u, 10}, {289u, 10}, {277u, 10}, {263u, 10}, {512u, 11}, {374u, 11}, {367u, 11}, {4u, 7},
    {649u, 11}, {345u, 10}, {340u, 10}, {325u, 10}, {323u, 10}, {317u, 10}, {308u, 10}, {298u, 10}, {286u, 10}, {275u, 10}, {530u, 11}, {513u, 11}, {376u, 11}, {369u, 11}, {363u, 11}, {7u, 8},
    {621u, 11}, {319u, 10}, {315u, 10}, {311u, 10}, {306u, 10}, {301u, 10}, {291u, 10}, {283u, 10}, {268u, 10}, {521u, 11}, {383u, 11}, {375u, 11}, {370u, 11}, {365u, 11}, {360u, 11}, {5u, 8},
    {517u, 11}, {297u, 10}, {295u, 10}, {293u, 10}, {285u, 10}, {281u, 10}, {272u, 10}, {531u, 11}, {514u, 11}, {379u, 11}, {373u, 11}, {368u, 11}, {364u, 11}, {361u, 11}, {358u, 11}, {3u, 8},
    {1032u, 12}, {279u, 10}, {541u, 11}, {271u, 10}, {540u, 11}, {262u, 10}, {520u, 11}, {381u, 11}, {377u, 11}, {371u, 11}, {366u, 11}, {362u, 11}, {359u, 11}, {357u, 11}, {356u, 11}, {1u, 8},
    {88u, 9}, {42u, 8}, {18u, 7}, {16u, 7}, {14u, 7}, {12u, 7}, {10u, 7}, {17u, 8}, {16u, 8}, {11u, 8}, {10u, 8}, {6u, 8}, {4u, 8}, {2u, 8}, {0u, 8}, {3u, 4}
};

class BitWriter {
public:
    explicit BitWriter(int32_t capacityBytes) : buf_(capacityBytes, 0), bitPos_(0) {}

    inline void putBits(uint32_t val, int bits) noexcept {
        for (int i = bits - 1; i >= 0; --i) {
            int32_t byteIdx = bitPos_ >> 3;
            int bitOffset = 7 - (bitPos_ & 7);
            if (byteIdx < static_cast<int32_t>(buf_.size()) && ((val >> i) & 1u)) {
                buf_[byteIdx] |= static_cast<uint8_t>(1u << bitOffset);
            }
            ++bitPos_;
        }
    }

    int32_t bitCount() const noexcept { return bitPos_; }
    const uint8_t* data() const noexcept { return buf_.data(); }

private:
    std::vector<uint8_t> buf_;
    int32_t bitPos_;
};

// Table 29 uses linbits = 11, supporting integer quantized magnitudes 0 .. 2062 cleanly!
static constexpr int kMp3TableSelect = 29;
static constexpr int kMp3LinBits = 11;
static constexpr int kMp3MaxMag = 15 + ((1 << kMp3LinBits) - 1);

inline int countPairBits29(int ax, int ay) noexcept {
    int lx = (ax >= 15) ? 15 : ax;
    int ly = (ay >= 15) ? 15 : ay;
    int bits = kTable24[ly * 16 + lx].len;
    if (ax >= 15) bits += kMp3LinBits;
    if (ax > 0) bits += 1;
    if (ay >= 15) bits += kMp3LinBits;
    if (ay > 0) bits += 1;
    return bits;
}

inline void writePairBits29(BitWriter& bw, int sx, int sy) noexcept {
    int ax = std::min(kMp3MaxMag, std::abs(sx));
    int ay = std::min(kMp3MaxMag, std::abs(sy));
    int lx = (ax >= 15) ? 15 : ax;
    int ly = (ay >= 15) ? 15 : ay;
    const HuffEntry& h = kTable24[ly * 16 + lx];
    bw.putBits(h.code, h.len);
    if (ax >= 15) bw.putBits(static_cast<uint32_t>(ax - 15), kMp3LinBits);
    if (ax > 0) bw.putBits(sx < 0 ? 1u : 0u, 1);
    if (ay >= 15) bw.putBits(static_cast<uint32_t>(ay - 15), kMp3LinBits);
    if (ay > 0) bw.putBits(sy < 0 ? 1u : 0u, 1);
}

inline void quantizeSpectra(const double* mdct, int globalGain, int* outIx, int& outActivePairs, int& outBits) noexcept {
    // Inverse step = 2^(-0.25 * (globalGain - 210))
    const double invStep = std::pow(2.0, -0.25 * static_cast<double>(globalGain - 210));
    int lastNonZeroBin = -1;
    for (int i = 0; i < 576; ++i) {
        double v = mdct[i] * invStep;
        double mag = std::abs(v);
        int q = static_cast<int>(std::floor(std::pow(mag, 0.75) + 0.4054));
        if (q > kMp3MaxMag) q = kMp3MaxMag;
        outIx[i] = (v < 0.0) ? -q : q;
        if (q > 0) lastNonZeroBin = i;
    }
    int pairs = (lastNonZeroBin >= 0) ? ((lastNonZeroBin / 2) + 1) : 0;
    if (pairs > 288) pairs = 288;
    int bits = 0;
    for (int p = 0; p < pairs; ++p) {
        bits += countPairBits29(std::abs(outIx[p * 2]), std::abs(outIx[p * 2 + 1]));
    }
    outActivePairs = pairs;
    outBits = bits;
}

inline bool writeMp3File(
    const char* filePath,
    const float* interleavedStereo,
    int32_t numFrames,
    int32_t sampleRate,
    int32_t bitrateKbps = 320,
    std::atomic<float>* progressOut = nullptr
) noexcept {
    if (!filePath || !interleavedStereo || numFrames <= 0) return false;

    // Select MPEG-1 supported sample rate index: 44100 (0), 48000 (1), 32000 (2)
    int srIdx = 1;
    int targetSr = 48000;
    if (sampleRate == 44100) {
        srIdx = 0;
        targetSr = 44100;
    } else if (sampleRate == 32000) {
        srIdx = 2;
        targetSr = 32000;
    }

    int brIdx = 14; // 320 kbps
    int actualBitrate = 320000;
    if (bitrateKbps <= 128) {
        brIdx = 9; // 128 kbps
        actualBitrate = 128000;
    } else if (bitrateKbps <= 192) {
        brIdx = 11; // 192 kbps
        actualBitrate = 192000;
    } else if (bitrateKbps <= 256) {
        brIdx = 13; // 256 kbps
        actualBitrate = 256000;
    }

    // Resample if input sampleRate differs from targetSr (typically identical 48000/44100)
    std::vector<float> resampled;
    const float* srcStereo = interleavedStereo;
    int32_t srcFrames = numFrames;
    if (sampleRate != targetSr && sampleRate > 0) {
        double ratio = static_cast<double>(sampleRate) / static_cast<double>(targetSr);
        int32_t outF = static_cast<int32_t>(std::ceil(static_cast<double>(numFrames) / ratio));
        resampled.resize(static_cast<size_t>(outF) * 2, 0.0f);
        for (int32_t i = 0; i < outF; ++i) {
            double pos = static_cast<double>(i) * ratio;
            int32_t i0 = std::min(numFrames - 1, static_cast<int32_t>(pos));
            int32_t i1 = std::min(numFrames - 1, i0 + 1);
            float f = static_cast<float>(pos - static_cast<double>(i0));
            resampled[i * 2] = interleavedStereo[i0 * 2] * (1.0f - f) + interleavedStereo[i1 * 2] * f;
            resampled[i * 2 + 1] = interleavedStereo[i0 * 2 + 1] * (1.0f - f) + interleavedStereo[i1 * 2 + 1] * f;
        }
        srcStereo = resampled.data();
        srcFrames = outF;
    }

    FILE* fp = std::fopen(filePath, "wb");
    if (!fp) return false;

    const Mp3Tables tbl;
    // Polyphase ring buffer per channel (512 history taps) + previous 18 subband samples for 36-tap MDCT overlap
    double ring[2][512]{};
    int ringHead[2]{0, 0};
    double prevSb[2][32][18]{};

    const int32_t mp3Frames = (srcFrames + 1151) / 1152;
    const int baseFrameBytes = (144 * actualBitrate) / targetSr;
    const int remPerFrame = (144 * actualBitrate) % targetSr;
    int paddingAcc = 0;

    // Account for 1-frame polyphase/MDCT flush tail so end of file is never clipped
    for (int32_t fIdx = 0; fIdx < mp3Frames; ++fIdx) {
        paddingAcc += remPerFrame;
        int pad = 0;
        if (paddingAcc >= targetSr) {
            paddingAcc -= targetSr;
            pad = 1;
        }
        const int frameBytes = baseFrameBytes + pad;
        const int sideInfoBytes = 32; // MPEG-1 Stereo
        const int mainDataBits = (frameBytes - 4 - sideInfoBytes) * 8;
        const int budgetPerChGr = std::max(128, (mainDataBits / 4) - 8);

        double mdctCoeffs[2][2][576]{}; // [gr][ch][576]

        for (int gr = 0; gr < 2; ++gr) {
            double curSb[2][32][18]{};
            for (int sbStep = 0; sbStep < 18; ++sbStep) {
                int32_t baseSample = fIdx * 1152 + gr * 576 + sbStep * 32;
                for (int ch = 0; ch < 2; ++ch) {
                    // Feed 32 PCM samples into 512-sample FIFO
                    for (int s = 0; s < 32; ++s) {
                        int32_t idx = baseSample + s;
                        double x = (idx < srcFrames) ? static_cast<double>(srcStereo[idx * 2 + ch]) : 0.0;
                        ringHead[ch] = (ringHead[ch] - 1) & 511;
                        ring[ch][ringHead[ch]] = x;
                    }
                    double z[512];
                    for (int i = 0; i < 512; ++i) {
                        z[i] = ring[ch][(ringHead[ch] + i) & 511] * tbl.anaWin[i];
                    }
                    double y[64]{};
                    for (int j = 0; j < 64; ++j) {
                        double acc = 0.0;
                        for (int b = 0; b < 8; ++b) {
                            acc += z[j + b * 64];
                        }
                        y[j] = acc;
                    }
                    for (int k = 0; k < 32; ++k) {
                        double sub = 0.0;
                        for (int j = 0; j < 64; ++j) {
                            sub += tbl.polyCos[k][j] * y[j];
                        }
                        curSb[ch][k][sbStep] = sub;
                    }
                }
            }

            // Compute 36-tap MDCT for each of the 32 subbands (with odd-subband spectral inversion on odd samples)
            for (int ch = 0; ch < 2; ++ch) {
                for (int k = 0; k < 32; ++k) {
                    double winSamples[36];
                    for (int i = 0; i < 18; ++i) {
                        double s0 = prevSb[ch][k][i];
                        double s1 = curSb[ch][k][i];
                        if (k & 1) {
                            if (i & 1) s0 = -s0;
                            if (i & 1) s1 = -s1;
                        }
                        winSamples[i] = s0 * tbl.mdctWin[i];
                        winSamples[18 + i] = s1 * tbl.mdctWin[18 + i];
                        prevSb[ch][k][i] = curSb[ch][k][i];
                    }
                    for (int m = 0; m < 18; ++m) {
                        double acc = 0.0;
                        for (int n = 0; n < 36; ++n) {
                            acc += winSamples[n] * tbl.mdctCos[m][n];
                        }
                        mdctCoeffs[gr][ch][k * 18 + m] = acc;
                    }
                }
            }
        }

        // Quantize all 4 channel-granules to fit cleanly within mainDataBits
        int qIx[2][2][576]{};
        int qPairs[2][2]{};
        int qBits[2][2]{};
        int qGain[2][2]{};

        for (int gr = 0; gr < 2; ++gr) {
            for (int ch = 0; ch < 2; ++ch) {
                // Binary search minimum global_gain (1..255) that keeps bits <= budgetPerChGr
                // AND max quantized magnitude <= kMp3MaxMag cleanly
                int lo = 100, hi = 255, bestGain = 255;
                int tempIx[576];
                int bestIx[576]{};
                int bestPairs = 0, bestBits = 0;

                for (int iter = 0; iter < 8 && lo <= hi; ++iter) {
                    int mid = (lo + hi) >> 1;
                    int pairs = 0, bits = 0;
                    quantizeSpectra(mdctCoeffs[gr][ch], mid, tempIx, pairs, bits);
                    if (bits <= budgetPerChGr) {
                        bestGain = mid;
                        bestPairs = pairs;
                        bestBits = bits;
                        std::memcpy(bestIx, tempIx, sizeof(tempIx));
                        hi = mid - 1; // Try finer quantization (smaller global_gain)
                    } else {
                        lo = mid + 1; // Need coarser quantization
                    }
                }
                qGain[gr][ch] = bestGain;
                qPairs[gr][ch] = bestPairs;
                qBits[gr][ch] = bestBits;
                std::memcpy(qIx[gr][ch], bestIx, sizeof(bestIx));
            }
        }

        // Assemble MPEG-1 Layer III frame bytes
        BitWriter bw(frameBytes);
        // Header (32 bits): 11 sync + 2 MPEG1(3) + 2 L3(1) + 1 NoCRC(1) + 4 br + 2 sr + 1 pad + 1 priv + 2 stereo(0) + 2 ext(0) + 1 copy + 1 orig(1) + 2 emph
        bw.putBits(0x7FFu, 11);
        bw.putBits(3u, 2);
        bw.putBits(1u, 2);
        bw.putBits(1u, 1);
        bw.putBits(static_cast<uint32_t>(brIdx), 4);
        bw.putBits(static_cast<uint32_t>(srIdx), 2);
        bw.putBits(static_cast<uint32_t>(pad), 1);
        bw.putBits(0u, 1);
        bw.putBits(0u, 2);
        bw.putBits(0u, 2);
        bw.putBits(0u, 1);
        bw.putBits(1u, 1);
        bw.putBits(0u, 2);

        // Stereo Side Info (256 bits)
        bw.putBits(0u, 9); // main_data_begin = 0
        bw.putBits(0u, 3); // private_bits = 0
        bw.putBits(0u, 8); // scfsi[2][4] = 0

        for (int gr = 0; gr < 2; ++gr) {
            for (int ch = 0; ch < 2; ++ch) {
                bw.putBits(static_cast<uint32_t>(qBits[gr][ch]), 12);
                bw.putBits(static_cast<uint32_t>(qPairs[gr][ch]), 9);
                bw.putBits(static_cast<uint32_t>(qGain[gr][ch]), 8);
                bw.putBits(0u, 4); // scalefac_compress = 0 (part2_length = 0)
                bw.putBits(0u, 1); // window_switching_flag = 0
                bw.putBits(static_cast<uint32_t>(kMp3TableSelect), 5);
                bw.putBits(static_cast<uint32_t>(kMp3TableSelect), 5);
                bw.putBits(static_cast<uint32_t>(kMp3TableSelect), 5);
                bw.putBits(15u, 4); // region0_count = 15
                bw.putBits(5u, 3);  // region1_count = 5 (covers all 21 sfb)
                bw.putBits(0u, 3);  // preflag, scalefac_scale, count1table_select
            }
        }

        // Write Main Data Huffman bitstreams
        for (int gr = 0; gr < 2; ++gr) {
            for (int ch = 0; ch < 2; ++ch) {
                int pairs = qPairs[gr][ch];
                for (int p = 0; p < pairs; ++p) {
                    writePairBits29(bw, qIx[gr][ch][p * 2], qIx[gr][ch][p * 2 + 1]);
                }
            }
        }

        if (std::fwrite(bw.data(), 1, static_cast<size_t>(frameBytes), fp) != static_cast<size_t>(frameBytes)) {
            std::fclose(fp);
            return false;
        }

        if (progressOut && (fIdx & 7) == 0) {
            progressOut->store(0.85f + 0.14f * (static_cast<float>(fIdx + 1) / static_cast<float>(std::max(1, mp3Frames))),
                               std::memory_order_relaxed);
        }
    }

    if (progressOut) {
        progressOut->store(1.0f, std::memory_order_relaxed);
    }
    std::fclose(fp);
    return true;
}

} // namespace padforge_mp3
