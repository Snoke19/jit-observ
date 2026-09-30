package com.observe;

import com.observe.command.CommandLine;

public class Main {

    public static void main(String[] args) {
        int exitCode = new picocli.CommandLine(new CommandLine()).execute(args);

        System.exit(exitCode);
    }
}
