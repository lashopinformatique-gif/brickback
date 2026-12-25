package io.github.brickback.core;

/** Ready-made boards to start from. Labels are given by the caller, already translated. */
public final class Templates {
    private Templates() { }

    public interface Words { String get(String key); }

    public static final String[] ALL = {"train", "car", "tank", "crane", "sliders", "empty"};

    // palette indexes, see Palette
    private static final int RED = 0, YELLOW = 1, BLUE = 2, GREEN = 3, ORANGE = 4, WHITE = 6;

    public static Profile make(String kind, Words w) {
        Profile p = new Profile();
        p.name = w.get(kind);
        switch (kind) {
            case "train":
                p.portrait = true;
                Control speed = slider(p, 0, 0, 5, 20, w.get("speed"), RED, 0, false);
                speed.soft = true;
                Control lights = button(p, 5, 0, 7, 4, w.get("lights"), YELLOW);
                lights.toggle = true;
                lights.a.add(new Target(0, 1));
                sound(p, 5, 4, w.get("whistle"), ORANGE, "whistle", false);
                sound(p, 5, 8, w.get("rolling"), BLUE, "train", true);
                sound(p, 5, 12, w.get("departure"), GREEN, "departure", false);
                sound(p, 5, 16, w.get("brakes"), WHITE, "brakes", false);
                break;
            case "car":
                slider(p, 0, 0, 5, 12, w.get("drive"), RED, 0, true).padAxis = "TRIGGERS";
                slider(p, 14, 8, 10, 4, w.get("steer"), BLUE, 1, true).padAxis = "LX";
                Control l = button(p, 7, 0, 6, 4, w.get("lights"), YELLOW);
                l.toggle = true;
                l.a.add(new Target(0, 2));
                Control horn = button(p, 7, 5, 6, 4, w.get("horn"), ORANGE);
                horn.action = Control.Action.SOUND;
                horn.sound = "horn";
                break;
            case "tank":
                Control j = new Control(Profile.newId(), Control.Type.JOYSTICK);
                j.w = 11; j.h = 12; j.label = w.get("drive"); j.color = GREEN; j.tank = true; j.padAxis = "L";
                j.a.add(new Target(0, 0));
                Target right = new Target(0, 1);
                right.invert = true; // motors usually face each other
                j.b.add(right);
                p.controls.add(j);
                slider(p, 13, 0, 5, 12, w.get("output") + " 3", ORANGE, 2, true);
                slider(p, 19, 0, 5, 12, w.get("output") + " 4", BLUE, 3, true);
                break;
            case "crane":
                String[] names = {w.get("drive"), w.get("turn"), w.get("lift"), w.get("winch")};
                for (int i = 0; i < 4; i++) slider(p, i * 6, 0, 6, 12, names[i], i, i, true);
                break;
            case "sliders":
                for (int i = 0; i < 4; i++) slider(p, i * 6, 0, 6, 12, w.get("output") + " " + (i + 1), i, i, false);
                break;
            default:
        }
        return p;
    }

    private static Control slider(Profile p, int x, int y, int w, int h, String label, int color, int port, boolean spring) {
        Control c = new Control(Profile.newId(), Control.Type.SLIDER);
        c.x = x; c.y = y; c.w = w; c.h = h;
        c.label = label; c.color = color; c.spring = spring;
        c.a.add(new Target(0, port));
        p.controls.add(c);
        return c;
    }

    private static Control button(Profile p, int x, int y, int w, int h, String label, int color) {
        Control c = new Control(Profile.newId(), Control.Type.BUTTON);
        c.x = x; c.y = y; c.w = w; c.h = h;
        c.label = label; c.color = color;
        p.controls.add(c);
        return c;
    }

    private static void sound(Profile p, int x, int y, String label, int color, String sound, boolean loop) {
        Control c = button(p, x, y, 7, 4, label, color);
        c.action = Control.Action.SOUND;
        c.sound = sound;
        c.loop = loop;
    }
}
