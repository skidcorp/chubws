package xyz.skidcorp.chubws.event;

public class RenderWorldLastEvent {
    public final float partialTicks;

    public RenderWorldLastEvent(float partialTicks) {
        this.partialTicks = partialTicks;
    }
}
