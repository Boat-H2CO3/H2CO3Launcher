#include <stddef.h>

/*
 * Minimal utmp compatibility for OSHI's FFM lookups on Android bionic, which
 * does not export the utmp family. Returning no entries makes OSHI report no
 * logged-in terminal users instead of failing LinuxOperatingSystemFFM init.
 */
#define EXPORT __attribute__((visibility("default")))

EXPORT void setutxent(void) {}
EXPORT void endutxent(void) {}
EXPORT void *getutxent(void) { return NULL; }
EXPORT void *getutxid(const void *id) { (void) id; return NULL; }
EXPORT void *getutxline(const void *line) { (void) line; return NULL; }
EXPORT void *pututxline(const void *line) { (void) line; return NULL; }
EXPORT int utmpxname(const char *file) { (void) file; return 0; }
