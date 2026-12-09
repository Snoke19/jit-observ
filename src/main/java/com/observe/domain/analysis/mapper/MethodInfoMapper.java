package com.observe.domain.analysis.mapper;

import com.observe.domain.analysis.model.methods.CompilationEntry;
import com.observe.domain.analysis.model.methods.CompiledMethodInfo;
import com.observe.domain.session.dto.CompilationTimelineEntryDto;
import com.observe.domain.session.dto.MethodInfoDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

@Mapper(unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface MethodInfoMapper {

    MethodInfoMapper INSTANCE = Mappers.getMapper(MethodInfoMapper.class);

    @Mapping(target = "id", expression = "java(info.getMethodId() == null ? null : info.getMethodId().toString())")
    @Mapping(target = "methodName", source = "memberName")
    @Mapping(target = "signature", source = "classSignature")
    @Mapping(target = "returnTypeName", source = "returnTypeName")
    @Mapping(target = "paramTypeNames", source = "paramTypeNames")
    @Mapping(target = "compilationTimelineEntries", source = "compilations")
    @Mapping(target = "modifiers", source = "modifiers")
    @Mapping(target = "constructor", source = "constructor")
    @Mapping(target = "bytecodeSizeBytes", source = "bytecodeSizeBytes")
    @Mapping(target = "bytecodeInstructionCount", source = "bytecodeInstructionCount")
    @Mapping(target = "exceptionHandlerCount", source = "exceptionHandlerCount")
    @Mapping(target = "lineTableEntryCount", source = "lineTableEntryCount")
    @Mapping(target = "firstSourceLine", source = "firstSourceLine")
    @Mapping(target = "lastSourceLine", source = "lastSourceLine")
    MethodInfoDto toDto(CompiledMethodInfo info);

    @Mapping(target = "compileId", source = "compileId")
    @Mapping(target = "failureReason", source = "failureReason")
    @Mapping(target = "failed", constant = "false") // TODO: add into parse logic for parsing failed compilations
    @Mapping(target = "stale", source = "stale")
    @Mapping(target = "emitted", source = "emitted")
    @Mapping(target = "compiler", source = "compiler")
    @Mapping(target = "compilationKind", source = "compilationKind")
    @Mapping(target = "level", source = "level")
    @Mapping(target = "queuedSeconds", source = "queuedSeconds")
    @Mapping(target = "compileStartSeconds", source = "startSeconds")
    @Mapping(target = "methodEmitSeconds", source = "emitSeconds")
    @Mapping(target = "iicount", source = "iicount")
    @Mapping(target = "nativeSize", source = "nativeSize")
    @Mapping(target = "osrBci", source = "osrBci")
    @Mapping(target = "bytes", source = "bytes")
    @Mapping(target = "count", source = "count")
    @Mapping(target = "backEdgeCount", source = "backEdgeCount")
    @Mapping(target = "blocking", source = "blocking")
    CompilationTimelineEntryDto toTimelineEntryDto(CompilationEntry entry);
}