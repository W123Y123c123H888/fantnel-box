#define _GNU_SOURCE
#include <dlfcn.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <stdarg.h>
#include <fcntl.h>
#include <sys/stat.h>
#include <sys/types.h>
#include <unistd.h>

typedef int (*fn_open)(const char *, int, ...);
typedef int (*fn_openat)(int, const char *, int, ...);
typedef FILE *(*fn_fopen)(const char *, const char *);
typedef int (*fn_stat)(const char *, struct stat *);
typedef int (*fn_access)(const char *, int);

static fn_open     real_open, real_open64;
static fn_openat   real_openat, real_openat64;
static fn_fopen    real_fopen, real_fopen64;
static fn_stat     real_stat, real_lstat;
static fn_access   real_access;

static const char *resolve(const char *path)
{
    const char *stub;
    if (!path || !path[0]) return path;
    if (strcmp(path, "/proc/net/tcp") && strcmp(path, "/proc/net/tcp6")) return path;
    stub = getenv("FANTNEL_TCP_STUB");
    if (!stub || !stub[0]) return path;
    return stub;
}

int open(const char *p, int f, ...)
{
    mode_t m = 0;
    if (f & O_CREAT) { va_list ap; va_start(ap, f); m = va_arg(ap, mode_t); va_end(ap); }
    if (!real_open) real_open = (fn_open) dlsym(RTLD_NEXT, "open");
    return real_open(resolve(p), f, m);
}

int open64(const char *p, int f, ...)
{
    mode_t m = 0;
    if (f & O_CREAT) { va_list ap; va_start(ap, f); m = va_arg(ap, mode_t); va_end(ap); }
    if (!real_open64) real_open64 = (fn_open) dlsym(RTLD_NEXT, "open64");
    return real_open64(resolve(p), f, m);
}

int openat(int d, const char *p, int f, ...)
{
    mode_t m = 0;
    if (f & O_CREAT) { va_list ap; va_start(ap, f); m = va_arg(ap, mode_t); va_end(ap); }
    if (!real_openat) real_openat = (fn_openat) dlsym(RTLD_NEXT, "openat");
    return real_openat(d, resolve(p), f, m);
}

int openat64(int d, const char *p, int f, ...)
{
    mode_t m = 0;
    if (f & O_CREAT) { va_list ap; va_start(ap, f); m = va_arg(ap, mode_t); va_end(ap); }
    if (!real_openat64) real_openat64 = (fn_openat) dlsym(RTLD_NEXT, "openat64");
    return real_openat64(d, resolve(p), f, m);
}

FILE *fopen(const char *p, const char *mode)
{
    if (!real_fopen) real_fopen = (fn_fopen) dlsym(RTLD_NEXT, "fopen");
    return real_fopen(resolve(p), mode);
}

FILE *fopen64(const char *p, const char *mode)
{
    if (!real_fopen64) real_fopen64 = (fn_fopen) dlsym(RTLD_NEXT, "fopen64");
    return real_fopen64(resolve(p), mode);
}

int stat(const char *p, struct stat *b)
{
    if (!real_stat) real_stat = (fn_stat) dlsym(RTLD_NEXT, "stat");
    return real_stat(resolve(p), b);
}

int lstat(const char *p, struct stat *b)
{
    if (!real_lstat) real_lstat = (fn_stat) dlsym(RTLD_NEXT, "lstat");
    return real_lstat(resolve(p), b);
}

int access(const char *p, int m)
{
    if (!real_access) real_access = (fn_access) dlsym(RTLD_NEXT, "access");
    return real_access(resolve(p), m);
}
