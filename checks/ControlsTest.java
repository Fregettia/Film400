package studio.film400;

public class ControlsTest {
  public static void main(String[] args) {
    Controls c = new Controls();
    c.configure(-6, 6, 1f / 3, .5f, 10);
    assert c.limit(-9) == -6 && c.limit(7) == 6 && c.value(1).equals("+0.33 EV");
    assert c.stops().toString().equals("[0.5, 1.0, 1.5, 2.0, 3.0, 5.0]");
    c.zoom = 2;
    c.ev = 5;
    assert c.crop(4000) == 2000;
    c.configure(0, 0, 0, 1, 1);
    assert c.ev == 0 && c.zoom == 1 && c.stops().size() == 1;
    c.configure(-12, 12, .25f, 1, 4);
    assert c.stops().size() == 4;
    System.out.println("controls passed");
  }
}
