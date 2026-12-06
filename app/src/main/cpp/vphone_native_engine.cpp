#include <jni.h>
#include <string>
#include <vector>
#include <unistd.h>
#include <sys/stat.h>
#include <sys/wait.h>
#include <fcntl.h>
#include <errno.h>
#include <cstring>
#include <android/log.h>

#define LOG_TAG "VPhoneNativeEngine"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

static bool ensureDir(const std::string &path) {
    struct stat st{};
    if (stat(path.c_str(), &st) == 0 && S_ISDIR(st.st_mode)) {
        return true;
    }
    return mkdir(path.c_str(), 0755) == 0 || errno == EEXIST;
}

static bool fileExists(const std::string &path) {
    struct stat st{};
    return stat(path.c_str(), &st) == 0;
}

static bool isExecutable(const std::string &path) {
    return access(path.c_str(), X_OK) == 0;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_vphonesim_emulator_engine_NativeContainerBridge_nativeGetEngineInfo(
        JNIEnv *env,
        jobject /* this */) {
#if defined(__aarch64__)
    const char *abi = "arm64-v8a";
#elif defined(__arm__)
    const char *abi = "armeabi-v7a";
#elif defined(__x86_64__)
    const char *abi = "x86_64";
#else
    const char *abi = "unknown";
#endif
    std::string info = std::string("VPhoneSim Native C++ Engine v2.0 (ABI: ") + abi + ", POSIX+PRoot/Twoyi Hook Ready)";
    return env->NewStringUTF(info.c_str());
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_vphonesim_emulator_engine_NativeContainerBridge_nativePrepareContainerDirs(
        JNIEnv *env,
        jobject /* this */,
        jstring jContainerRoot) {
    const char *rootC = env->GetStringUTFChars(jContainerRoot, nullptr);
    if (!rootC) return JNI_FALSE;
    std::string root(rootC);
    env->ReleaseStringUTFChars(jContainerRoot, rootC);

    std::vector<std::string> subdirs = {
            root,
            root + "/rootfs",
            root + "/rootfs/bin",
            root + "/rootfs/etc",
            root + "/rootfs/tmp",
            root + "/rootfs/proc",
            root + "/rootfs/sys",
            root + "/rootfs/dev",
            root + "/rootfs/sdcard",
            root + "/rootfs/system",
            root + "/rootfs/system/xbin",
            root + "/rootfs/data",
            root + "/bin",
            root + "/roms"
    };

    bool ok = true;
    for (const auto &d : subdirs) {
        if (!ensureDir(d)) {
            LOGE("Failed to create dir: %s (%s)", d.c_str(), strerror(errno));
            ok = false;
        }
    }
    LOGI("Prepared isolated container directory at %s", root.c_str());
    return ok ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_vphonesim_emulator_engine_NativeContainerBridge_nativeIsProotRuntimeReady(
        JNIEnv *env,
        jobject /* this */,
        jstring jProotBinaryPath,
        jstring jRootfsPath) {
    const char *prootC = env->GetStringUTFChars(jProotBinaryPath, nullptr);
    const char *rootfsC = env->GetStringUTFChars(jRootfsPath, nullptr);

    std::string prootPath = prootC ? prootC : "";
    std::string rootfsPath = rootfsC ? rootfsC : "";

    if (prootC) env->ReleaseStringUTFChars(jProotBinaryPath, prootC);
    if (rootfsC) env->ReleaseStringUTFChars(jRootfsPath, rootfsC);

    bool hasProot = !prootPath.empty() && isExecutable(prootPath);
    bool hasShell = fileExists(rootfsPath + "/bin/sh") ||
                    fileExists(rootfsPath + "/system/bin/sh") ||
                    fileExists(rootfsPath + "/usr/bin/sh");

    return (hasProot && hasShell) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_vphonesim_emulator_engine_NativeContainerBridge_nativeExecProotCommand(
        JNIEnv *env,
        jobject /* this */,
        jstring jProotPath,
        jstring jRootfsPath,
        jstring jTmpDir,
        jstring jCommand,
        jboolean jFakeRoot) {

    const char *prootC = env->GetStringUTFChars(jProotPath, nullptr);
    const char *rootfsC = env->GetStringUTFChars(jRootfsPath, nullptr);
    const char *tmpC = env->GetStringUTFChars(jTmpDir, nullptr);
    const char *cmdC = env->GetStringUTFChars(jCommand, nullptr);

    std::string prootPath = prootC ? prootC : "";
    std::string rootfsPath = rootfsC ? rootfsC : "";
    std::string tmpDir = tmpC ? tmpC : "/tmp";
    std::string command = cmdC ? cmdC : "";

    if (prootC) env->ReleaseStringUTFChars(jProotPath, prootC);
    if (rootfsC) env->ReleaseStringUTFChars(jRootfsPath, rootfsC);
    if (tmpC) env->ReleaseStringUTFChars(jTmpDir, tmpC);
    if (cmdC) env->ReleaseStringUTFChars(jCommand, cmdC);

    if (!isExecutable(prootPath)) {
        return env->NewStringUTF("[native-error] proot binary is missing or not executable.");
    }

    std::string guestShell = "/bin/sh";
    if (fileExists(rootfsPath + "/system/bin/sh")) {
        guestShell = "/system/bin/sh";
    } else if (fileExists(rootfsPath + "/bin/sh")) {
        guestShell = "/bin/sh";
    } else {
        return env->NewStringUTF("[native-error] No guest /bin/sh or /system/bin/sh found inside rootfs.");
    }

    int pipefd[2];
    if (pipe(pipefd) != 0) {
        return env->NewStringUTF("[native-error] Failed to create IPC pipe.");
    }

    pid_t pid = fork();
    if (pid < 0) {
        close(pipefd[0]);
        close(pipefd[1]);
        return env->NewStringUTF("[native-error] fork() failed.");
    }

    if (pid == 0) {
        // Child process: execute inside proot isolated container
        close(pipefd[0]);
        dup2(pipefd[1], STDOUT_FILENO);
        dup2(pipefd[1], STDERR_FILENO);
        close(pipefd[1]);

        setenv("PROOT_TMP_DIR", tmpDir.c_str(), 1);
        setenv("PROOT_NO_SECCOMP", "1", 1);
        setenv("HOME", "/root", 1);
        setenv("PATH", "/system/xbin:/system/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin", 1);

        std::vector<const char *> args;
        args.push_back(prootPath.c_str());
        args.push_back("--link2symlink");
        if (jFakeRoot == JNI_TRUE) {
            args.push_back("-0");
        }
        args.push_back("-r");
        args.push_back(rootfsPath.c_str());
        args.push_back("-b");
        args.push_back("/dev");
        args.push_back("-b");
        args.push_back("/proc");
        args.push_back("-w");
        args.push_back("/");
        args.push_back(guestShell.c_str());
        args.push_back("-c");
        args.push_back(command.c_str());
        args.push_back(nullptr);

        execv(prootPath.c_str(), const_cast<char *const *>(args.data()));
        _exit(127);
    }

    // Parent process: collect container output
    close(pipefd[1]);
    std::string output;
    char buffer[1024];
    ssize_t bytesRead;
    while ((bytesRead = read(pipefd[0], buffer, sizeof(buffer) - 1)) > 0) {
        buffer[bytesRead] = '\0';
        output.append(buffer);
        if (output.size() > 32768) {
            output.append("\n[output truncated]");
            break;
        }
    }
    close(pipefd[0]);

    int status = 0;
    waitpid(pid, &status, 0);

    if (output.empty()) {
        output = "(command completed with exit status " + std::to_string(WEXITSTATUS(status)) + ")";
    }
    return env->NewStringUTF(output.c_str());
}
