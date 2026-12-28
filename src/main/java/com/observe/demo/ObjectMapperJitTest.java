package com.observe.demo;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;

public class ObjectMapperJitTest {

    private static volatile int checksum;

    public static void main(String[] args) throws Exception {
        ObjectMapper mapper = JsonMapper.builder().build();
        Person person = new Person("Alex", 30);

        int total = 200_000;

        for (int i = 0; i < total; i++) {
            String json = mapper.writeValueAsString(person);
            Person copy = mapper.readValue(json, Person.class);
            checksum += copy.age();
        }

        System.out.println("JSON test complete; checksum = " + checksum);
    }

    public record Person(String name, int age) {
    }
}
