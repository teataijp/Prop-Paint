package com.paintedprophunt.api;

/** Burst and ragdoll of an elimination, late sync, cleanup. Implemented by the remains module; driven by GameListener. */
public interface RemainsService {
    default int count() { return 0; }
}
