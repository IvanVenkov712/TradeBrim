package com.tradebrim.execution;

import org.springframework.boot.SpringApplication;

public class TestExecutionApplication {

	public static void main(String[] args) {
		SpringApplication.from(ExecutionApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
