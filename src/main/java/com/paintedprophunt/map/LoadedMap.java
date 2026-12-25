package com.paintedprophunt.map;

import com.paintedprophunt.api.MapService;

import java.util.Map;

/** A checked, immutable map in memory. An active match keeps the one it started with, whatever happens to the files. extra = pieces for "replace" motions. */
record LoadedMap(Manifest manifest, Blueprint print, Map<String, Blueprint> extra, MapService.Info info) {}
