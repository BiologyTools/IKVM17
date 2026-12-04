using System.IO;

using System.IO.Compression;
using System.Linq;

using FluentAssertions;

using IKVM.CoreLib.Jar;
using IKVM.CoreLib.Modules;

using Microsoft.VisualStudio.TestTools.UnitTesting;

namespace IKVM.CoreLib.Tests.Jar
{

    [TestClass]
    public class JarFileTests
    {

        [TestMethod]
        public void CanReadManifestVersion()
        {
            var z = new JarFile(Path.Combine("res", "helloworld", "helloworld-2.0.jar"));
            z.Manifest.MainAttributes.Should().Contain("Manifest-Version", "1.0");
        }

        [TestMethod]
        [DataRow("TrUe", 17)]
        [DataRow("yes", 8)]
        public void ResolvesVersionedEntriesFromTheMainManifest(string marker, int expected)
        {
            using var bytes = new MemoryStream();
            using (var archive = new ZipArchive(bytes, ZipArchiveMode.Create, leaveOpen: true))
            {
                using (var manifest = new StreamWriter(archive.CreateEntry("META-INF/MANIFEST.MF").Open()))
                    manifest.Write($"Manifest-Version: 1.0\r\nmUlTi-ReLeAsE: {marker}\r\n\r\nName: item\r\nMulti-Release: true\r\n\r\n");

                archive.CreateEntry("item");
                archive.CreateEntry("META-INF/versions/11/item");
                archive.CreateEntry("META-INF/versions/17/item");
                archive.CreateEntry("META-INF/versions/21/item");
                archive.CreateEntry("META-INF/versions/017/invalid");
                archive.CreateEntry("META-INF/versions/17/META-INF/invalid");
            }

            bytes.Position = 0;
            using var input = new ZipArchive(bytes, ZipArchiveMode.Read, leaveOpen: true);
            using var jar = new JarFile(input, RuntimeVersion.Parse("17"));
            jar.GetEntries().Select(entry => entry.Name).Should().BeEquivalentTo(new[] { "META-INF/MANIFEST.MF", "item" });
            jar.GetEntry("item").GetValueOrDefault().VersionFeature.Should().Be(expected);
        }

    }

}
