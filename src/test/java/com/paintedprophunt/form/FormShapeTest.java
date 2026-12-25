package com.paintedprophunt.form;

import com.paintedprophunt.api.Appearance;
import net.minecraft.nbt.CompoundTag;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Every body update brings a new Appearance object, so the shape cache must let go of the old ones. */
public final class FormShapeTest {
    public static void main(String[] args) throws Exception {
        List<WeakReference<Appearance>> old = new ArrayList<>();
        for (int i = 0; i < 2000; i++) {
            Appearance a = new Appearance(Appearance.Kind.HUMANOID, List.of(), Optional.empty(), new CompoundTag());
            FormShape s = FormShape.of(a);
            if (s != FormShape.of(a) || s.isBlock() || s.free.height() != 0.9f) throw new AssertionError("shape");
            old.add(new WeakReference<>(a));
        }
        long left = 2000;
        for (int i = 0; i < 40 && left > 20; i++) { System.gc(); Thread.sleep(25); left = old.stream().filter(r -> r.get() != null).count(); }
        if (left > 20) throw new AssertionError(left + " of 2000 forgotten looks are still in memory");
    }
}
