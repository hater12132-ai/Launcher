#include "MemScan.h"

#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <vector>

static bool parse_pattern(const char* text, std::vector<int>& out) {
    out.clear();
    const char* p = text;
    while (*p) {
        while (*p == ' ') ++p;
        if (!*p) break;
        if (p[0] == '?') {
            out.push_back(-1);
            while (*p && *p != ' ') ++p;
            continue;
        }
        char* end = nullptr;
        long v = strtol(p, &end, 16);
        if (end == p || v < 0 || v > 255) return false;
        out.push_back((int) v);
        p = end;
    }
    return !out.empty();
}

void* scan_module(const char* lib, const char* pattern) {
    if (!lib || !pattern) return nullptr;
    std::vector<int> pat;
    if (!parse_pattern(pattern, pat)) return nullptr;

    FILE* maps = fopen("/proc/self/maps", "r");
    if (!maps) return nullptr;

    void* found = nullptr;
    char line[1024];
    while (!found && fgets(line, sizeof(line), maps)) {
        if (!strstr(line, lib)) continue;
        unsigned long start = 0, end = 0;
        char perms[8] = {0};
        if (sscanf(line, "%lx-%lx %7s", &start, &end, perms) != 3) continue;
        if (perms[0] != 'r' || perms[2] != 'x') continue;

        const uint8_t* mem = (const uint8_t*) start;
        const size_t len = end - start;
        if (len < pat.size()) continue;
        for (size_t i = 0; i + pat.size() <= len; ++i) {
            size_t j = 0;
            while (j < pat.size() && (pat[j] < 0 || mem[i + j] == (uint8_t) pat[j])) ++j;
            if (j == pat.size()) { found = (void*) (mem + i); break; }
        }
    }
    fclose(maps);
    return found;
}
