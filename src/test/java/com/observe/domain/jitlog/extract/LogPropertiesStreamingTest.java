package com.observe.domain.jitlog.extract;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.xml.stream.XMLStreamException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static com.observe.domain.jitlog.extract.LogClasspathExtractor.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LogPropertiesStreamingTest {
    @TempDir
    Path directory;

    @Test
    void reads_split_text_and_cdata_without_buffering_the_properties_block() throws Exception {
        Path log = directory.resolve("log.xml");
        Files.writeString(log, "<root><properties>\n" + "unrelated=value\n".repeat(100_000)
            + "java.class.<![CDATA[path=target/]]>"
            + "classes:libs/a.jar\njava.home=<![CDATA[]]>\n</properties></root>");

        var properties = readConfigurationProperties(log);
        assertThat(properties).containsOnlyKeys(JAVA_CLASS_PATH);
        assertThat(classPathEntries(properties.get(JAVA_CLASS_PATH))).containsExactly("target/classes", "libs/a.jar");
    }

    @Test
    void rejects_dtd_and_external_entities() throws IOException {
        Path log = directory.resolve("unsafe.xml");
        Files.writeString(log, "<!DOCTYPE root [<!ENTITY external SYSTEM 'file:///secret'>]>"
            + "<root><properties>java.home=&external;</properties></root>");
        assertThatThrownBy(() -> readConfigurationProperties(log)).isInstanceOf(XMLStreamException.class);
    }

    @Test
    void reports_unreadable_input_and_malformed_xml() throws IOException {
        assertThatThrownBy(() -> readConfigurationProperties(directory.resolve("missing.xml")))
            .isInstanceOf(IOException.class);
        Path log = directory.resolve("broken.xml");
        Files.writeString(log, "<root><properties>java.home=broken");
        assertThatThrownBy(() -> readConfigurationProperties(log)).isInstanceOf(XMLStreamException.class);
    }

    @Test
    void splits_windows_and_unix_classpaths_without_splitting_drive_letters() {
        assertThat(classPathEntries("C:\\classes;D:\\lib\\a.jar")).containsExactly("C:\\classes", "D:\\lib\\a.jar");
        assertThat(classPathEntries("/classes:/lib/a.jar")).containsExactly("/classes", "/lib/a.jar");
        assertThat(classPathEntries("a:b")).containsExactly("a", "b");
        assertThat(classPathEntries("C:\\classes")).containsExactly("C:\\classes");
    }
}
