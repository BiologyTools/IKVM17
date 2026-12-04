using ikvm17.example;

var version = java.lang.Runtime.version();
var greeting = new Greeting(" IKVM17 ").render();
var hex = Greeting.hexByte(17);

if (version.feature() != 17 || greeting != "Hello, IKVM17!" || hex != "11")
    throw new InvalidOperationException("The Java 17 interoperability check failed.");

Console.WriteLine($"Java {version}");
Console.WriteLine(greeting);
Console.WriteLine($"HexFormat result: {hex}");
