package com.observe.infrastructure.jitlog.extract.info;

import com.chrisnewland.jitwatch.model.MetaClass;
import com.chrisnewland.jitwatch.model.MetaPackage;
import com.chrisnewland.jitwatch.model.PackageManager;
import com.observe.domain.jitlog.extract.info.ParserInfo;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Counts the classes JITWatch registered in its model while parsing the log.
 * Walks the package tree recursively and counts every class with a fully
 * qualified name; the result is stored in {@link ParserInfo} as
 * {@code modelClassesCount}.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ModelClassCounter {

    static int count(PackageManager packageManager) {
        if (packageManager == null || packageManager.getRootPackages() == null) return 0;

        int count = 0;
        for (MetaPackage root : packageManager.getRootPackages()) {
            count += countFromPackage(root);
        }
        return count;
    }

    private static int countFromPackage(MetaPackage metaPackage) {
        if (metaPackage == null) return 0;

        int count = 0;
        List<MetaClass> classes = metaPackage.getPackageClasses();

        if (classes != null) {
            for (MetaClass metaClass : classes) {
                if (metaClass != null && metaClass.getFullyQualifiedName() != null) {
                    count++;
                }
            }
        }

        List<MetaPackage> children = metaPackage.getChildPackages();
        if (children != null) {
            for (MetaPackage child : children) {
                count += countFromPackage(child);
            }
        }
        return count;
    }
}
