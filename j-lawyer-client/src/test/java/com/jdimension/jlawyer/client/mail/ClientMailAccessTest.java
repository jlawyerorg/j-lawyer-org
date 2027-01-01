/*
 * Copyright (C) j-lawyer.org
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package com.jdimension.jlawyer.client.mail;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.Assert;
import org.junit.Test;

/**
 * The client accesses mailboxes through the server only. JavaMail is used for reading and
 * writing MIME messages, but must not be used to connect to a mail server.
 */
public class ClientMailAccessTest {

    /** JavaMail types that are only needed for a connection, as they appear in the constant pool of a class */
    private static final Pattern CONNECTION_TYPES = Pattern.compile("javax/mail/(Store|Transport|Folder)(?![A-Za-z])|com/sun/mail/(imap|pop3|smtp)/");

    @Test
    public void clientClassesDoNotUseMailServerConnections() throws Exception {
        List<Path> classes = clientClasses();
        Assert.assertTrue("only " + classes.size() + " classes found", classes.size() > 1000);

        List<String> offenders = classes.stream()
                .filter(ClientMailAccessTest::usesConnectionTypes)
                .map(p -> p.getFileName().toString())
                .sorted()
                .collect(Collectors.toList());
        Assert.assertTrue("direct mail server access in: " + offenders + " (if a source file no longer exists, run mvn clean)", offenders.isEmpty());
    }

    private static List<Path> clientClasses() throws IOException, URISyntaxException {
        Path root = Paths.get(EmailUtils.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(p -> p.toString().endsWith(".class")).collect(Collectors.toList());
        }
    }

    private static boolean usesConnectionTypes(Path classFile) {
        try {
            return CONNECTION_TYPES.matcher(new String(Files.readAllBytes(classFile), StandardCharsets.ISO_8859_1)).find();
        } catch (IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
    }
}
