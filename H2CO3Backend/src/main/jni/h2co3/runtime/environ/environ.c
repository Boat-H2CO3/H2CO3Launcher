//
// Created by maks on 24.09.2022.
//

#include <stdlib.h>
#include <android/log.h>
#include <assert.h>
#include <string.h>
#include "environ.h"

struct h2co3_environ_s *h2co3_environ;

__attribute__((constructor)) void h2co3_environ_init() {
    char *strptr_env = getenv("POJAV_ENVIRON");
    if (strptr_env == NULL) {
        __android_log_print(ANDROID_LOG_INFO, "Environ", "No H2CO3 environ found, creating...");
        h2co3_environ = malloc(sizeof(struct h2co3_environ_s));
        assert(h2co3_environ);
        memset(h2co3_environ, 0, sizeof(struct h2co3_environ_s));
        if (asprintf(&strptr_env, "%p", h2co3_environ) == -1) abort();
        setenv("POJAV_ENVIRON", strptr_env, 1);
        free(strptr_env);
    } else {
        __android_log_print(ANDROID_LOG_INFO, "Environ", "Found existing H2CO3 environ: %s", strptr_env);
        h2co3_environ = (void *) strtoul(strptr_env, NULL, 0x10);
    }
    __android_log_print(ANDROID_LOG_INFO, "Environ", "%p", h2co3_environ);
}