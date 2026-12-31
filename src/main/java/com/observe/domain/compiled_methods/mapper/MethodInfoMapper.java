package com.observe.domain.compiled_methods.mapper;

import com.observe.domain.compiled_methods.model.CompilationEntry;
import com.observe.domain.compiled_methods.model.CompiledMethodInfo;
import com.observe.domain.session.dto.methods.CompilationTimelineEntryDto;
import com.observe.domain.session.dto.methods.MethodBytecodeDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;
import org.mapstruct.factory.Mappers;

@Mapper(unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface MethodInfoMapper extends UuidMapping {

    MethodInfoMapper INSTANCE = Mappers.getMapper(MethodInfoMapper.class);

    @Mapping(target = "methodName", source = "memberName")
    @Mapping(target = "signature", source = "classSignature")
    @Mapping(target = "compilationTimelineEntries", source = "compilationEntries")
    MethodBytecodeDto toDto(CompiledMethodInfo info);

    @Mapping(target = "failureReason", source = "task.failureReason")
    @Mapping(target = "taskFailed", source = "taskDone.taskFailed")
    CompilationTimelineEntryDto toTimelineEntryDto(CompilationEntry entry);

    CompilationTimelineEntryDto.QueuedInfoDto toQueuedInfoDto(CompilationEntry.QueuedInfo queued);

    CompilationTimelineEntryDto.TaskInfoDto toTaskInfoDto(CompilationEntry.TaskInfo task);

    CompilationTimelineEntryDto.TaskDoneInfoDto toTaskDoneInfoDto(CompilationEntry.TaskDoneInfo taskDone);

    CompilationTimelineEntryDto.NmethodInfoDto toNmethodInfoDto(CompilationEntry.NmethodInfo nmethod);
}