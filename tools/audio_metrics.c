// macOS Core Audio. Read paths from stdin, return one line per recording.
#include <AudioToolbox/AudioToolbox.h>
#include <math.h>
#include <stdio.h>
#include <string.h>

static void measure(const char *path) {
    CFURLRef url = CFURLCreateFromFileSystemRepresentation(NULL, (const UInt8 *)path, strlen(path), false);
    ExtAudioFileRef file = NULL;
    OSStatus err = ExtAudioFileOpenURL(url, &file);
    CFRelease(url);
    AudioStreamBasicDescription src = {0};
    UInt32 size = sizeof(src);
    if (!err) err = ExtAudioFileGetProperty(file, kExtAudioFileProperty_FileDataFormat, &size, &src);
    unsigned channels = src.mChannelsPerFrame;
    if (!err && (channels < 1 || channels > 2 || !src.mSampleRate)) err = -1;
    AudioStreamBasicDescription dst = {
        src.mSampleRate, kAudioFormatLinearPCM, kAudioFormatFlagsNativeFloatPacked,
        4 * channels, 1, 4 * channels, channels, 32, 0
    };
    if (!err) err = ExtAudioFileSetProperty(file, kExtAudioFileProperty_ClientDataFormat, sizeof(dst), &dst);
    long frames = 0, last = 0, first = -1, clipped = 0;
    double peak = 0, power = 0;
    while (!err) {
        float samples[8192];
        UInt32 count = 4096;
        AudioBufferList buffers = {1, {{channels, sizeof(samples), samples}}};
        err = ExtAudioFileRead(file, &count, &buffers);
        if (err || !count) break;
        for (unsigned i = 0; i < count; ++i, ++frames) {
            double level = 0;
            for (unsigned c = 0; c < channels; ++c)
                level = fmax(level, fabs(samples[i * channels + c]));
            peak = fmax(peak, level);
            power += level * level;
            if (level >= .999) ++clipped;
            if (level >= .03) {
                if (first == -1) first = frames;
                last = frames;
            }
        }
    }
    if (file) ExtAudioFileDispose(file);
    if (err || !frames) printf("error %d\n", (int)err);
    else {
        double ms = 1000.0 / src.mSampleRate;
        printf("%.1f %.1f %.1f %.5f %.5f %.7f\n", frames * ms, first * ms,
               (frames - last - 1) * ms, peak, sqrt(power / frames), (double)clipped / frames);
    }
}
int main(void) {
    char path[4096];
    while (fgets(path, sizeof(path), stdin)) {
        path[strcspn(path, "\n")] = 0;
        measure(path);
    }
    return ferror(stdin) || ferror(stdout);
}
