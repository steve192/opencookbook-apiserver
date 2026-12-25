package com.sterul.opencookbookapiserver.services.instance;

import org.springframework.boot.SpringApplication;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

/** Ends the server so that whatever runs it, such as Docker's restart policy, starts it anew. */
@Component
public class ServerRestart {

    /** Not 0: a policy that restarts on failure only has to start it again too. */
    private static final int EXIT_CODE = 1;

    private final ApplicationContext context;

    public ServerRestart(ApplicationContext context) {
        this.context = context;
    }

    /** From a thread of its own, since closing the context waits for the ones that work for it. */
    public void restart() {
        new Thread(() -> System.exit(SpringApplication.exit(context, () -> EXIT_CODE)), "restart").start();
    }
}
