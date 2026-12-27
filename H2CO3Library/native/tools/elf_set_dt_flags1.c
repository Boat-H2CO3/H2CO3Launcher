/* Host build utility: OR additional DF_1_* bits into DT_FLAGS_1 of an ELF shared object.
 * Usage: elf_set_dt_flags1 <input.so> <output.so> <hex_or_decimal_bits>
 * Equivalent to linking with `-z global` (for bits=0x2): DT_FLAGS_1 is updated in place
 * in PT_DYNAMIC without changing file size or section layout.
 */
#include <stdio.h>
#include <stdlib.h>
#include <stdint.h>

static uint16_t rd16(const unsigned char *p) {
    return (uint16_t)(p[0] | ((uint16_t)p[1] << 8));
}
static uint32_t rd32(const unsigned char *p) {
    return (uint32_t)p[0] | ((uint32_t)p[1] << 8) | ((uint32_t)p[2] << 16) | ((uint32_t)p[3] << 24);
}
static uint64_t rd64(const unsigned char *p) {
    return (uint64_t)rd32(p) | ((uint64_t)rd32(p + 4) << 32);
}
static void wr32(unsigned char *p, uint32_t v) {
    p[0] = (unsigned char)(v & 0xff);
    p[1] = (unsigned char)((v >> 8) & 0xff);
    p[2] = (unsigned char)((v >> 16) & 0xff);
    p[3] = (unsigned char)((v >> 24) & 0xff);
}
static void wr64(unsigned char *p, uint64_t v) {
    wr32(p, (uint32_t)(v & 0xffffffffu));
    wr32(p + 4, (uint32_t)(v >> 32));
}

int main(int argc, char **argv) {
    if (argc != 4) {
        fprintf(stderr, "usage: elf_set_dt_flags1 <input.so> <output.so> <bits>\n");
        return 2;
    }
    uint64_t bits = strtoull(argv[3], NULL, 0);
    FILE *f = fopen(argv[1], "rb");
    if (!f) { perror("open input"); return 1; }
    if (fseek(f, 0, SEEK_END) != 0) { fclose(f); return 1; }
    long sz = ftell(f);
    if (sz < 64 || fseek(f, 0, SEEK_SET) != 0) { fclose(f); return 1; }
    size_t n = (size_t)sz;
    unsigned char *buf = (unsigned char *)malloc(n);
    if (!buf || fread(buf, 1, n, f) != n) { fclose(f); free(buf); return 1; }
    fclose(f);

    if (!(buf[0] == 0x7f && buf[1] == 'E' && buf[2] == 'L' && buf[3] == 'F')) {
        fprintf(stderr, "not an ELF file\n"); free(buf); return 1;
    }
    if (buf[5] != 1) { fprintf(stderr, "not little-endian ELF\n"); free(buf); return 1; }
    int is64 = (buf[4] == 2);
    if (!is64 && buf[4] != 1) { fprintf(stderr, "bad ELF class\n"); free(buf); return 1; }

    uint64_t phoff = is64 ? rd64(buf + 32) : rd32(buf + 28);
    uint16_t phentsize = is64 ? rd16(buf + 54) : rd16(buf + 42);
    uint16_t phnum = is64 ? rd16(buf + 56) : rd16(buf + 44);

    uint64_t dyn_off = 0, dyn_size = 0;
    int found_dyn = 0;
    for (uint16_t i = 0; i < phnum; i++) {
        size_t off = (size_t)(phoff + (uint64_t)i * phentsize);
        if (off + (size_t)phentsize > n) { fprintf(stderr, "phdr out of range\n"); free(buf); return 1; }
        if (rd32(buf + off) == 2) { /* PT_DYNAMIC */
            dyn_off = is64 ? rd64(buf + off + 8) : rd32(buf + off + 4);
            dyn_size = is64 ? rd64(buf + off + 32) : rd32(buf + off + 16);
            found_dyn = 1;
            break;
        }
    }
    if (!found_dyn || dyn_off + dyn_size > n) { fprintf(stderr, "no PT_DYNAMIC\n"); free(buf); return 1; }

    size_t esz = is64 ? 16 : 8;
    int patched = 0;
    for (uint64_t pos = dyn_off; pos + esz <= dyn_off + dyn_size; pos += esz) {
        uint64_t tag = is64 ? rd64(buf + pos) : rd32(buf + pos);
        if (tag == 0) break; /* DT_NULL */
        if (tag == 0x6ffffffbULL) { /* DT_FLAGS_1 */
            if (is64) wr64(buf + pos + 8, rd64(buf + pos + 8) | bits);
            else wr32(buf + pos + 4, rd32(buf + pos + 4) | (uint32_t)bits);
            patched = 1;
            break;
        }
    }
    if (!patched) { fprintf(stderr, "DT_FLAGS_1 entry not found\n"); free(buf); return 1; }

    FILE *out = fopen(argv[2], "wb");
    if (!out) { perror("open output"); free(buf); return 1; }
    if (fwrite(buf, 1, n, out) != n) { fclose(out); free(buf); return 1; }
    fclose(out);
    free(buf);
    return 0;
}
