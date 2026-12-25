package com.paintedprophunt.api;

/** Rifle, shots, prone. Implemented by the seeker module. */
public interface SeekerService {
    /** Gives a seeker the rifle and a full individual allowance from the match settings. */
    default void equip(Participant p) {}
    default void unequip(Participant p) {}
}
