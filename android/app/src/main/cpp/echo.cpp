// WebRTC's audio processing for Echo.kt: the echo canceller, AEC3, fed what
// the speaker plays, with the high-pass filter and moderate noise
// suppression.
#include <jni.h>

#include <memory>
#include <vector>

#include <modules/audio_processing/aec3/echo_canceller3.h>
#include <modules/audio_processing/include/audio_processing.h>

namespace {

// Until AEC3 has learned how loud xenon's voice comes back, it takes this
// much of it to come back, not all: behind the phone's own canceller, or
// with a headset, little does, and the default all wipes out the person
// cutting in (shared/libxenon/voice/README.md#cutting-in).
constexpr float kUnlearnedEcho = 0.03f;

struct Aec3 : webrtc::EchoControlFactory {
    std::unique_ptr<webrtc::EchoControl> Create(int rate, int played, int heard) override {
        webrtc::EchoCanceller3Config config;
        config.ep_strength.default_gain = kUnlearnedEcho;
        return std::make_unique<webrtc::EchoCanceller3>(config, std::nullopt, rate, played, heard);
    }
};

struct Echo {
    rtc::scoped_refptr<webrtc::AudioProcessing> apm;
    int heardRate, playedRate;
    std::vector<float> played; // less than a frame of what was played, until the rest comes
};

Echo *from(jlong handle) { return reinterpret_cast<Echo *>(handle); }

} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_dev_xenon_voice_Echo_make(JNIEnv *, jobject, jint heardRate, jint playedRate) {
    webrtc::AudioProcessing::Config config;
    config.echo_canceller.enabled = true;
    config.echo_canceller.mobile_mode = false; // AEC3; the mobile one cancels far less
    config.high_pass_filter.enabled = true;
    config.noise_suppression.enabled = true;
    config.noise_suppression.level = webrtc::AudioProcessing::Config::NoiseSuppression::kModerate;
    auto apm = webrtc::AudioProcessingBuilder().SetEchoControlFactory(std::make_unique<Aec3>()).Create();
    auto *echo = new Echo{apm, heardRate, playedRate, {}};
    echo->apm->ApplyConfig(config);
    return reinterpret_cast<jlong>(echo);
}

// played takes count samples from at, as they go to the speaker, and hands
// the canceller each whole 10 ms frame.
extern "C" JNIEXPORT void JNICALL
Java_dev_xenon_voice_Echo_played(JNIEnv *env, jobject, jlong handle, jfloatArray samples, jint at, jint count) {
    auto *echo = from(handle);
    auto &played = echo->played;
    size_t had = played.size(), frame = echo->playedRate / 100;
    played.resize(had + count);
    env->GetFloatArrayRegion(samples, at, count, played.data() + had);
    webrtc::StreamConfig stream(echo->playedRate, 1);
    size_t done = 0;
    for (; done + frame <= played.size(); done += frame) {
        float *part = played.data() + done;
        echo->apm->ProcessReverseStream(&part, stream, stream, &part);
    }
    played.erase(played.begin(), played.begin() + static_cast<long>(done));
}

// heard takes the echo out of the mic's first count samples, in place, in
// whole 10 ms frames; a part frame at the end is left as it is.
extern "C" JNIEXPORT void JNICALL
Java_dev_xenon_voice_Echo_heard(JNIEnv *env, jobject, jlong handle, jfloatArray samples, jint count) {
    auto *echo = from(handle);
    const int frame = echo->heardRate / 100;
    jfloat *sound = env->GetFloatArrayElements(samples, nullptr);
    webrtc::StreamConfig stream(echo->heardRate, 1);
    for (int at = 0; at + frame <= count; at += frame) {
        float *part = sound + at;
        echo->apm->ProcessStream(&part, stream, stream, &part);
    }
    env->ReleaseFloatArrayElements(samples, sound, 0);
}
