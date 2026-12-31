package com.observe.infrastructure.jitlog.extract.info;

import com.chrisnewland.jitwatch.model.MetaClass;
import com.chrisnewland.jitwatch.model.PackageManager;
import com.observe.infrastructure.jitlog.extract.PackageTraversal;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ModelClassCounter {

    static int count(PackageManager packageManager) {
        int count = 0;
        for (MetaClass metaClass : PackageTraversal.classes(packageManager)) {
            if (metaClass.getFullyQualifiedName() != null) {
                count++;
            }
        }
        return count;
    }
}
