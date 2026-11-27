#include "GotHook.h"

#include <elf.h>
#include <link.h>
#include <string.h>
#include <sys/mman.h>
#include <unistd.h>

#if defined(__aarch64__)
#  define REL_JUMP_SLOT R_AARCH64_JUMP_SLOT
#  define REL_GLOB_DAT   R_AARCH64_GLOB_DAT
#elif defined(__x86_64__)
#  define REL_JUMP_SLOT R_X86_64_JUMP_SLOT
#  define REL_GLOB_DAT   R_X86_64_GLOB_DAT
#else
#  error "GotHook: unsupported architecture"
#endif

namespace {

struct Request {
    const char* lib;
    const char* symbol;   // null for base lookups
    void*       replacement;
    void**      original;
    int         patched;
    uintptr_t   base;
};

uintptr_t fixup(uintptr_t ptr, uintptr_t bias) {
    // Some linkers rewrite d_ptr to absolute addresses, some leave vaddrs.
    return ptr < bias ? bias + ptr : ptr;
}

bool in_relro(const dl_phdr_info* info, uintptr_t addr) {
    for (int i = 0; i < info->dlpi_phnum; ++i) {
        const ElfW(Phdr)& ph = info->dlpi_phdr[i];
        if (ph.p_type != PT_GNU_RELRO) continue;
        uintptr_t start = info->dlpi_addr + ph.p_vaddr;
        if (addr >= start && addr < start + ph.p_memsz) return true;
    }
    return false;
}

bool patch_slot(const dl_phdr_info* info, void** slot, Request* req) {
    if (*slot == req->replacement) return false;

    const uintptr_t page_size = (uintptr_t) sysconf(_SC_PAGESIZE);
    const uintptr_t page = (uintptr_t) slot & ~(page_size - 1);
    const bool relro = in_relro(info, (uintptr_t) slot);

    if (mprotect((void*) page, page_size, PROT_READ | PROT_WRITE) != 0) return false;
    if (req->original && *req->original == nullptr) *req->original = *slot;
    *slot = req->replacement;
    if (relro) mprotect((void*) page, page_size, PROT_READ);
    return true;
}

void patch_table(const dl_phdr_info* info, const Elf64_Rela* rela, size_t bytes,
                 const Elf64_Sym* symtab, const char* strtab, Request* req) {
    const size_t count = bytes / sizeof(Elf64_Rela);
    for (size_t i = 0; i < count; ++i) {
        const Elf64_Xword type = ELF64_R_TYPE(rela[i].r_info);
        if (type != REL_JUMP_SLOT && type != REL_GLOB_DAT) continue;
        const Elf64_Xword idx = ELF64_R_SYM(rela[i].r_info);
        if (idx == 0) continue;
        if (strcmp(strtab + symtab[idx].st_name, req->symbol) != 0) continue;
        void** slot = (void**) (info->dlpi_addr + rela[i].r_offset);
        if (patch_slot(info, slot, req)) ++req->patched;
    }
}

int visit(dl_phdr_info* info, size_t, void* data) {
    Request* req = (Request*) data;
    if (!info->dlpi_name || !strstr(info->dlpi_name, req->lib)) return 0;

    const uintptr_t bias = info->dlpi_addr;
    const Elf64_Dyn* dyn = nullptr;
    uintptr_t lowest = 0;

    for (int i = 0; i < info->dlpi_phnum; ++i) {
        const ElfW(Phdr)& ph = info->dlpi_phdr[i];
        if (ph.p_type == PT_DYNAMIC) dyn = (const Elf64_Dyn*) (bias + ph.p_vaddr);
        if (ph.p_type == PT_LOAD) {
            uintptr_t start = bias + ph.p_vaddr;
            if (lowest == 0 || start < lowest) lowest = start;
        }
    }
    req->base = lowest;
    if (!req->symbol || !dyn) return 1;

    const Elf64_Sym* symtab = nullptr;
    const char* strtab = nullptr;
    const Elf64_Rela* jmprel = nullptr;
    const Elf64_Rela* rela = nullptr;
    size_t jmprel_size = 0, rela_size = 0;

    for (const Elf64_Dyn* d = dyn; d->d_tag != DT_NULL; ++d) {
        switch (d->d_tag) {
            case DT_SYMTAB:   symtab  = (const Elf64_Sym*)  fixup(d->d_un.d_ptr, bias); break;
            case DT_STRTAB:   strtab  = (const char*)       fixup(d->d_un.d_ptr, bias); break;
            case DT_JMPREL:   jmprel  = (const Elf64_Rela*) fixup(d->d_un.d_ptr, bias); break;
            case DT_PLTRELSZ: jmprel_size = d->d_un.d_val; break;
            case DT_RELA:     rela    = (const Elf64_Rela*) fixup(d->d_un.d_ptr, bias); break;
            case DT_RELASZ:   rela_size = d->d_un.d_val; break;
            default: break;
        }
    }
    if (!symtab || !strtab) return 1;

    if (jmprel && jmprel_size) patch_table(info, jmprel, jmprel_size, symtab, strtab, req);
    if (rela && rela_size)     patch_table(info, rela, rela_size, symtab, strtab, req);
    return 1;  // stop iterating
}

}  // namespace

int got_hook(const char* lib, const char* symbol, void* replacement, void** original) {
    if (!lib || !symbol || !replacement) return 0;
    Request req{lib, symbol, replacement, original, 0, 0};
    dl_iterate_phdr(visit, &req);
    return req.patched;
}

uintptr_t lib_base(const char* lib) {
    if (!lib) return 0;
    Request req{lib, nullptr, nullptr, nullptr, 0, 0};
    dl_iterate_phdr(visit, &req);
    return req.base;
}
