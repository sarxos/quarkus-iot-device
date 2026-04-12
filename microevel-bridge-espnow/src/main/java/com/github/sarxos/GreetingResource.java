package com.github.sarxos;

import javax.enterprise.event.Observes;
import javax.ws.rs.GET;
import javax.ws.rs.Path;
import javax.ws.rs.Produces;
import javax.ws.rs.core.MediaType;

import com.pi4j.Pi4J;
import com.pi4j.io.serial.FlowControl;
import com.pi4j.io.serial.Parity;
import com.pi4j.io.serial.Serial;
import com.pi4j.io.serial.StopBits;
import com.pi4j.util.Console;

import io.quarkus.runtime.StartupEvent;

@Path("/hello")
public class GreetingResource {

	public void setup(@Observes StartupEvent event) throws InterruptedException {
		
		var console = new Console();
		var pi4j = Pi4J.newAutoContext();

		var serial = pi4j.create(Serial.newConfigBuilder(pi4j)
		        .use_9600_N81()
		        .dataBits_8()
		        .parity(Parity.NONE)
		        .stopBits(StopBits._1)
		        .flowControl(FlowControl.NONE)
		        .id("my-serial")
		        .device("/dev/serial0")
		        .provider("pigpio-serial")
		        .build());
		serial.open();

		// Wait till the serial port is open
		console.print("Waiting till serial port is open");
		while (!serial.isOpen()) {
		    Thread.sleep(250);
		}

		console.print("Serial port is open");

		while (serial.isOpen()) {
		    Thread.sleep(500);
		}

		
	}
	
    @GET
    @Produces(MediaType.TEXT_PLAIN)
    public String hello() {
        return "Hello from RESTEasy Reactive";
    }

}
