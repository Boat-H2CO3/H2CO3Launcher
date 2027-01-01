#ifndef H2CO3_RUNTIME_LOG_H
#define H2CO3_RUNTIME_LOG_H

#include <stdio.h>

#define H2CO3_INTERNAL_LOG(x...) do { \
    printf("[H2CO3 Internal] %s:%d\n", __FILE__, __LINE__); \
    printf(x); \
    printf("\n"); \
    } while (0)

#define H2CO3_LOG(x...) do { \
    printf(x); \
    printf("\n"); \
    } while (0)

#endif
