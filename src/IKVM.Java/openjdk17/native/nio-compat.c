#include <jni.h>
#include <stdio.h>

#include "jni_util.h"

/* The baseline IKVM libjvm provides the error string for the last native call. */
JNIEXPORT jint JNICALL JVM_GetLastErrorString(char *buffer, int length);

JNIEXPORT void JNICALL
JNU_ThrowIOExceptionWithMessageAndLastError(JNIEnv *env, const char *message)
{
    char error[256];
    if (JVM_GetLastErrorString(error, sizeof(error)) <= 0) {
        JNU_ThrowIOException(env, message);
        return;
    }

    char detail[512];
    if (message != NULL && message[0] != '\0') {
        snprintf(detail, sizeof(detail), "%s (%s)", error, message);
    } else {
        snprintf(detail, sizeof(detail), "%s", error);
    }

    jstring text = JNU_NewStringPlatform(env, detail);
    if (text != NULL) {
        jthrowable exception = (jthrowable)JNU_NewObjectByName(env, "java/io/IOException", "(Ljava/lang/String;)V", text);
        if (exception != NULL)
            (*env)->Throw(env, exception);
    }
}
