#pragma once
/* Signature scan over r-x mappings whose path contains `lib`.
 * pattern: hex bytes separated by spaces, "??" = wildcard. Returns first match or nullptr. */
void* scan_module(const char* lib, const char* pattern);
