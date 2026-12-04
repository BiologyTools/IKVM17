using System;
using System.Collections.Immutable;
using System.IO;
using System.Text;

namespace IKVM.CoreLib.Jar
{

    /// <summary>
    /// The Manifest class is used to maintain Manifest entry names and their associated Attributes. There are main
    /// Manifest Attributes as well as per-entry Attributes. For information on the Manifest format, please see the
    /// Manifest format specification.
    /// </summary>
    internal class Manifest
    {

        static readonly char[] ManifestNameValueSeparatorChars = [':'];

        readonly ImmutableDictionary<string, string> _mainAttributes;
        readonly ImmutableDictionary<string, ImmutableDictionary<string, string>> _attributes;

        /// <summary>
        /// Initializes a new instance.
        /// </summary>
        /// <param name="reader"></param>
        public Manifest(TextReader reader)
        {
            var attributes = ImmutableDictionary.CreateBuilder<string, ImmutableDictionary<string, string>>();

            // read the remaining sections
            while (ReadSection(reader) is { } section)
            {
                if (_mainAttributes is null)
                {
                    section = section.Remove("Name");
                    _mainAttributes = section;
                }
                else
                {
                    if (section.TryGetValue("Name", out var name))
                    {
                        section = section.Remove("Name");
                        attributes[name] = section;
                    }
                    else
                    {
                        throw new FormatException("Non-main manifest section missing Name attribute.");
                    }
                }
            }

            if (_mainAttributes is null)
                throw new FormatException("Could not find main manifest section.");

            // finalize non-main sections
            _attributes = attributes.ToImmutable();
        }

        /// <summary>
        /// Initializes a new instance.
        /// </summary>
        /// <param name="stream"></param>
        public Manifest(Stream stream) :
            this(new StreamReader(stream))
        {

        }

        /// <summary>
        /// Initializes a new instance.
        /// </summary>
        /// <param name="value"></param>
        public Manifest(string value) :
            this(new StringReader(value))
        {

        }

        /// <summary>
        /// Reads a section of the manifest data in from the reader.
        /// </summary>
        /// <param name="reader"></param>
        static ImmutableDictionary<string, string>? ReadSection(TextReader reader)
        {
            var attributes = ImmutableDictionary.CreateBuilder<string, string>(StringComparer.OrdinalIgnoreCase);
            string? name = null;
            var value = new StringBuilder();

            // read until we hit an empty line or the end of the file
            while (reader.ReadLine() is string line && line.Length != 0)
            {
                if (line[0] == ' ')
                {
                    if (name != null)
                        value.Append(line, 1, line.Length - 1);
                    continue;
                }

                if (name != null)
                    attributes[name] = value.ToString();

                var parts = line.Split(ManifestNameValueSeparatorChars, 2);
                name = parts.Length == 2 ? parts[0].Trim() : null;
                value.Clear();
                if (name != null)
                    value.Append(parts[1].StartsWith(" ", StringComparison.Ordinal) ? parts[1].Substring(1) : parts[1]);
            }

            if (name != null)
                attributes[name] = value.ToString();

            // only return attributes if there is any
            return attributes.Count > 0 ? attributes.ToImmutable() : null;
        }

        internal static ImmutableDictionary<string, string> ReadMainAttributes(TextReader reader) =>
            ReadSection(reader) ?? ImmutableDictionary<string, string>.Empty;

        internal static bool IsMultiRelease(IImmutableDictionary<string, string> attributes) =>
            attributes.TryGetValue("Multi-Release", out var value) && string.Equals(value, "true", StringComparison.OrdinalIgnoreCase);

        /// <summary>
        /// Returns the main Attributes for the Manifest.
        /// </summary>
        public ImmutableDictionary<string, string> MainAttributes => _mainAttributes;

        /// <summary>
        /// Returns the Attributes for the specified entry name.
        /// </summary>
        public ImmutableDictionary<string, ImmutableDictionary<string, string>> Attributes => _attributes;

    }

}
