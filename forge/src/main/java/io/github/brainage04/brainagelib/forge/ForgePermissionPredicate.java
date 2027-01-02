package io.github.brainage04.brainagelib.forge;

import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.server.permissions.PermissionSetSupplier;

/**
 * Custom {@link PermissionSetSupplier} predicate recognized by {@code CommandBoxPermissionMixin}
 * when Minecraft 26.4 converts command nodes into {@code ParseBox} and {@code SuggestionBox}.
 */
public final class ForgePermissionPredicate<T extends PermissionSetSupplier>
        implements Predicate<T> {
    private final Predicate<PermissionSetSupplier> delegate;

    public ForgePermissionPredicate(final Predicate<PermissionSetSupplier> delegate) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
    }

    @Override
    public boolean test(final T supplier) {
        return this.delegate.test(supplier);
    }

    @SuppressWarnings("unchecked")
    public <S extends PermissionSetSupplier> Predicate<S> cast() {
        return (Predicate<S>) this;
    }
}
