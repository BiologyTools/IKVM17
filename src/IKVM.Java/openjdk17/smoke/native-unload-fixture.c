#include <windows.h>

__declspec(dllexport) int fixture_value(void) { return 17; }
__declspec(dllexport) int __stdcall JNI_OnLoad(void* vm, void* reserved) { return 0x00010008; }
__declspec(dllexport) long long __stdcall Java_NativeUnload17Victim_handle(void* env, void* type) {
    return (long long)GetModuleHandleA("ikvm-native-unload-fixture.dll");
}
__declspec(dllexport) void __stdcall JNI_OnUnload(void* vm, void* reserved) {
    char path[2048];
    if (GetEnvironmentVariableA("IKVM_UNLOAD_MARKER", path, sizeof(path)) > 0) {
        HANDLE file = CreateFileA(path, GENERIC_WRITE, FILE_SHARE_READ, NULL, CREATE_ALWAYS, 0, NULL);
        if (file != INVALID_HANDLE_VALUE) {
            DWORD written;
            WriteFile(file, "unloaded", 8, &written, NULL);
            CloseHandle(file);
        }
    }
}
