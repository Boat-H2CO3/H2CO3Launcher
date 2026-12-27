//! Placeholder libawt_headless.so. JRE's real libawt_headless.so is preloaded by Java;
//! this file provides the named shared object with 0 exported symbols (matching the
//! legacy empty native library) and is linked into libawt_xawt.so via DT_NEEDED.
