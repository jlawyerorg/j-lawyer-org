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
package com.jdimension.jlawyer.services;

import org.junit.Assert;
import org.junit.Test;

/**
 * Detection of well-known IMAP folders (sent, trash, drafts, inbox) via SPECIAL-USE attributes
 * and folder names.
 */
public class EmailWellKnownFolderTest {

    @Test
    public void detectsSpecialUseAttributes() {
        Assert.assertEquals(MailFolderDTO.WELL_KNOWN_SENT,
                EmailService.imapSpecialUse(new String[]{"\\HasNoChildren", "\\Sent"}));
        Assert.assertEquals(MailFolderDTO.WELL_KNOWN_TRASH,
                EmailService.imapSpecialUse(new String[]{"\\trash"}));
        Assert.assertEquals(MailFolderDTO.WELL_KNOWN_DRAFTS,
                EmailService.imapSpecialUse(new String[]{"\\Drafts", "\\HasChildren"}));
    }

    @Test
    public void noSpecialUseWithoutMatchingAttribute() {
        Assert.assertNull(EmailService.imapSpecialUse((String[]) null));
        Assert.assertNull(EmailService.imapSpecialUse(new String[0]));
        Assert.assertNull(EmailService.imapSpecialUse(new String[]{"\\HasNoChildren", "\\Archive", "\\Junk"}));
    }

    @Test
    public void detectsWellKnownFoldersByName() {
        Assert.assertEquals(MailFolderDTO.WELL_KNOWN_INBOX, EmailService.imapWellKnownByName("INBOX"));
        Assert.assertEquals(MailFolderDTO.WELL_KNOWN_SENT, EmailService.imapWellKnownByName("Gesendet"));
        Assert.assertEquals(MailFolderDTO.WELL_KNOWN_SENT, EmailService.imapWellKnownByName("sent items"));
        Assert.assertEquals(MailFolderDTO.WELL_KNOWN_TRASH, EmailService.imapWellKnownByName("Papierkorb"));
        Assert.assertEquals(MailFolderDTO.WELL_KNOWN_DRAFTS, EmailService.imapWellKnownByName("Entwürfe"));
        Assert.assertNull(EmailService.imapWellKnownByName("Sent Messages"));
        Assert.assertNull(EmailService.imapWellKnownByName("Mandanten"));
        Assert.assertNull(EmailService.imapWellKnownByName(null));
    }

    @Test
    public void folderDepthIgnoresInboxNamespacePrefix() {
        Assert.assertEquals(0, EmailService.imapFolderDepth("Sent", '.'));
        Assert.assertEquals(0, EmailService.imapFolderDepth("INBOX", '.'));
        Assert.assertEquals(0, EmailService.imapFolderDepth("INBOX.Sent", '.'));
        Assert.assertEquals(0, EmailService.imapFolderDepth("inbox/Gesendet", '/'));
        Assert.assertEquals(2, EmailService.imapFolderDepth("Archiv/2023/Gesendet", '/'));
        Assert.assertEquals(2, EmailService.imapFolderDepth("INBOX.Archiv.2023.Gesendet", '.'));
    }
}
