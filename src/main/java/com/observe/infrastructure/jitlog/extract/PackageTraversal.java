package com.observe.infrastructure.jitlog.extract;

import com.chrisnewland.jitwatch.model.MetaClass;
import com.chrisnewland.jitwatch.model.MetaPackage;
import com.chrisnewland.jitwatch.model.PackageManager;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PackageTraversal {

    public static List<MetaClass> classes(PackageManager packageManager) {
        if (packageManager == null) return List.of();

        List<MetaClass> classes = new ArrayList<>();
        List<MetaPackage> roots = packageManager.getRootPackages();
        if (roots != null) {
            for (MetaPackage root : roots) {
                collect(root, classes);
            }
        }
        return classes;
    }

    private static void collect(MetaPackage metaPackage, List<MetaClass> classes) {
        if (metaPackage == null) return;

        List<MetaClass> packageClasses = metaPackage.getPackageClasses();
        if (packageClasses != null) {
            for (MetaClass metaClass : packageClasses) {
                if (metaClass != null) {
                    classes.add(metaClass);
                }
            }
        }

        List<MetaPackage> children = metaPackage.getChildPackages();
        if (children != null) {
            for (MetaPackage child : children) {
                collect(child, classes);
            }
        }
    }
}
