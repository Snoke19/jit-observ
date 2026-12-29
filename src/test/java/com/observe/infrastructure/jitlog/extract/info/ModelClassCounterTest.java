package com.observe.infrastructure.jitlog.extract.info;

import com.chrisnewland.jitwatch.model.MetaClass;
import com.chrisnewland.jitwatch.model.MetaPackage;
import com.chrisnewland.jitwatch.model.PackageManager;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ModelClassCounterTest {

    private static MetaClass metaClass(String fqn) {
        MetaClass metaClass = mock(MetaClass.class);
        when(metaClass.getFullyQualifiedName()).thenReturn(fqn);
        return metaClass;
    }

    private static MetaPackage metaPackage(List<MetaClass> classes, List<MetaPackage> children) {
        MetaPackage metaPackage = mock(MetaPackage.class);
        when(metaPackage.getPackageClasses()).thenReturn(classes);
        when(metaPackage.getChildPackages()).thenReturn(children);
        return metaPackage;
    }

    @Test
    void returns_zero_when_package_manager_is_null() {
        assertThat(ModelClassCounter.count(null)).isZero();
    }

    @Test
    void returns_zero_when_root_packages_is_null_or_empty() {
        PackageManager nullRoots = mock(PackageManager.class);
        when(nullRoots.getRootPackages()).thenReturn(null);
        assertThat(ModelClassCounter.count(nullRoots)).isZero();

        PackageManager emptyRoots = mock(PackageManager.class);
        when(emptyRoots.getRootPackages()).thenReturn(List.of());
        assertThat(ModelClassCounter.count(emptyRoots)).isZero();
    }

    @Test
    void counts_classes_recursively_across_roots_and_nested_packages() {
        MetaPackage leaf = metaPackage(
            List.of(metaClass("com.example.sub.A"), metaClass("com.example.sub.B")),
            null
        );
        MetaPackage root1 = metaPackage(
            List.of(metaClass("com.example.Root1")),
            List.of(leaf)
        );
        MetaPackage root2 = metaPackage(
            List.of(metaClass("org.other.Root2")),
            List.of()
        );

        PackageManager manager = mock(PackageManager.class);
        when(manager.getRootPackages()).thenReturn(List.of(root1, root2));

        assertThat(ModelClassCounter.count(manager)).isEqualTo(4);
    }

    @Test
    void ignores_null_packages_null_classes_and_classes_without_fqn() {
        MetaPackage child = metaPackage(
            Arrays.asList(null, metaClass(null), metaClass("com.example.ValidChild")),
            null
        );
        MetaPackage root = metaPackage(
            Arrays.asList(metaClass("com.example.ValidRoot"), null, metaClass(null)),
            Arrays.asList(null, child)
        );
        MetaPackage emptyNullLists = metaPackage(null, null);

        PackageManager manager = mock(PackageManager.class);
        when(manager.getRootPackages()).thenReturn(Arrays.asList(null, root, emptyNullLists));

        assertThat(ModelClassCounter.count(manager)).isEqualTo(2);
    }
}
