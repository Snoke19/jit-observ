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
    @Mapping(target = "modifiers", source = "modifiers")
    @Mapping(target = "constructor", source = "constructor")
    @Mapping(target = "bytecodeSizeBytes", source = "bytecodeSizeBytes")
    @Mapping(target = "bytecodeInstructionCount", source = "bytecodeInstructionCount")
    @Mapping(target = "exceptionHandlerCount", source = "exceptionHandlerCount")
    @Mapping(target = "lineTableEntryCount", source = "lineTableEntryCount")
    @Mapping(target = "firstSourceLine", source = "firstSourceLine")
    @Mapping(target = "lastSourceLine", source = "lastSourceLine")
    @Mapping(target = "compilationTimelineEntries", source = "compilations")
    MethodInfoDto toDto(CompiledMethodInfo info);

    CompilationTimelineEntryDto toTimelineEntryDto(CompilationEntry entry);

    CompilationTimelineEntryDto.QueuedInfoDto toQueuedInfoDto(CompilationEntry.QueuedInfo queued);

    CompilationTimelineEntryDto.TaskInfoDto toTaskInfoDto(CompilationEntry.TaskInfo task);

    CompilationTimelineEntryDto.TaskDoneInfoDto toTaskDoneInfoDto(CompilationEntry.TaskDoneInfo taskDone);

    CompilationTimelineEntryDto.NmethodInfoDto toNmethodInfoDto(CompilationEntry.NmethodInfo nmethod);
}