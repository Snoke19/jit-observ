package com.observe.domain.analysis.report.methods;

import com.chrisnewland.jitwatch.model.IMetaMember;
import com.chrisnewland.jitwatch.model.IReadOnlyJITDataModel;
import com.chrisnewland.jitwatch.model.MemberSignatureParts;
import com.chrisnewland.jitwatch.model.MetaClass;
import com.chrisnewland.jitwatch.model.bytecode.ClassBC;
import com.chrisnewland.jitwatch.model.bytecode.MemberBytecode;
import com.chrisnewland.jitwatch.util.ClassUtil;
import com.chrisnewland.jitwatch.util.ParseUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Resolves a member's bytecode through JITWatch's model and configured class
 * locations. The result says which step failed instead of only returning null:
 * the class is not modelled, cannot be loaded from the locations, has no
 * readable class file, or has no matching member in that class file.
 *
 * <p>The member overload is what report extraction uses. The class-name
 * overload additionally registers a class that the parser never saw on a
 * {@code [Loaded ...]} line, using JITWatch's own late-loading over the
 * configured locations.
 */
public final class JitWatchBytecodeLookup {

    private JitWatchBytecodeLookup() {
    }

    public static Result lookup(IReadOnlyJITDataModel model,
                                IMetaMember member,
                                List<String> classLocations) {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(member, "member");
        Objects.requireNonNull(classLocations, "classLocations");

        MetaClass metaClass = member.getMetaClass();
        if (metaClass == null) {
            return new Result(Status.CLASS_NOT_IN_MODEL, member, null);
        }

        return load(model, metaClass, member, classLocations);
    }

    /**
     * Looks up a class by name, registering it when the parser never saw it,
     * then loads its bytecode and finds the member with the supplied signature.
     * A null return type never matches a method (JITWatch treats it as a
     * constructor signature), so pass the declared return type for methods.
     */
    public static Result lookup(IReadOnlyJITDataModel model,
                                String className,
                                String methodName,
                                String[] parameterTypes,
                                String returnTypeName,
                                List<String> classLocations) {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(className, "className");
        Objects.requireNonNull(methodName, "methodName");
        Objects.requireNonNull(classLocations, "classLocations");

        MetaClass metaClass = findMetaClass(model, className);
        if (metaClass == null) {
            Registration registration = register(model, className);
            if (registration.metaClass() == null) {
                return new Result(registration.status(), null, null);
            }
            metaClass = registration.metaClass();
        }

        // Load the class bytecode before the member search so a missing method
        // can be told apart from an unreadable class file.
        ClassBC classBytecode = metaClass.getClassBytecode(model, classLocations);
        if (classBytecode == null) {
            return new Result(Status.CLASS_BYTECODE_UNAVAILABLE, null, null);
        }

        IMetaMember member = metaClass.getMemberForSignature(signature(
            className, methodName, returnTypeName, parameterTypes));
        if (member == null) {
            return new Result(Status.MEMBER_NOT_FOUND, null, null);
        }

        return load(model, metaClass, member, classLocations);
    }

    private static Result load(IReadOnlyJITDataModel model,
                               MetaClass metaClass,
                               IMetaMember member,
                               List<String> classLocations) {
        ClassBC classBytecode = metaClass.getClassBytecode(model, classLocations);
        if (classBytecode == null) {
            return new Result(Status.CLASS_BYTECODE_UNAVAILABLE, member, null);
        }

        MemberBytecode bytecode = member.getMemberBytecode();
        if (bytecode == null) {
            return new Result(Status.MEMBER_NOT_FOUND, member, null);
        }

        return new Result(Status.BYTECODE_AVAILABLE, member, bytecode);
    }

    private static MemberSignatureParts signature(String className,
                                                  String methodName,
                                                  String returnTypeName,
                                                  String[] parameterTypes) {
        List<String> params = new ArrayList<>();
        if (parameterTypes != null) {
            params.addAll(List.of(parameterTypes));
        }
        return MemberSignatureParts.fromParts(className, methodName, returnTypeName, params);
    }

    private static MetaClass findMetaClass(IReadOnlyJITDataModel model, String className) {
        return model.getPackageManager() == null
            ? null
            : model.getPackageManager().getMetaClass(className);
    }

    private static Registration register(IReadOnlyJITDataModel model, String className) {
        try {
            MetaClass metaClass = ParseUtil.lateLoadMetaClass(model, className);
            if (metaClass != null) {
                return new Registration(null, metaClass);
            }
        } catch (RuntimeException | LinkageError e) {
            // Fall back to the model: registration may have succeeded before
            // failing on one of the class's members.
        }

        MetaClass registered = findMetaClass(model, className);
        if (registered != null) {
            return new Registration(null, registered);
        }

        try {
            ClassUtil.loadClassWithoutInitialising(className);
            return new Registration(Status.CLASS_NOT_IN_MODEL, null);
        } catch (ClassNotFoundException | LinkageError e) {
            return new Registration(Status.CLASS_NOT_FOUND, null);
        }
    }

    public enum Status {
        CLASS_NOT_IN_MODEL,
        CLASS_NOT_FOUND,
        CLASS_BYTECODE_UNAVAILABLE,
        MEMBER_NOT_FOUND,
        BYTECODE_AVAILABLE
    }

    public record Result(Status status, IMetaMember member, MemberBytecode bytecode) {

        public boolean isAvailable() {
            return status == Status.BYTECODE_AVAILABLE;
        }
    }

    private record Registration(Status status, MetaClass metaClass) {
    }
}
