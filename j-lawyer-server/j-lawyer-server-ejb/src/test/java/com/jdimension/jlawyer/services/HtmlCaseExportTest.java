/*
 * Copyright (C) 2026 Jens Kutschke
 *
 * This file is part of j-lawyer.org.
 *
 * j-lawyer.org is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * j-lawyer.org is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with j-lawyer.org.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.jdimension.jlawyer.services;

import com.jdimension.jlawyer.persistence.ArchiveFileAddressesBean;
import com.jdimension.jlawyer.persistence.ArchiveFileBean;
import com.jdimension.jlawyer.persistence.ArchiveFileBeanFacadeLocal;
import com.jdimension.jlawyer.persistence.ArchiveFileDocumentsBean;
import com.jdimension.jlawyer.persistence.ArchiveFileGroupsBean;
import com.jdimension.jlawyer.persistence.ArchiveFileHistoryBean;
import com.jdimension.jlawyer.persistence.ArchiveFileTagsBean;
import com.jdimension.jlawyer.persistence.CaseAccountEntry;
import com.jdimension.jlawyer.persistence.Group;
import com.jdimension.jlawyer.persistence.Invoice;
import com.jdimension.jlawyer.pojo.DataBucket;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import java.util.zip.ZipFile;
import javax.ejb.SessionContext;
import org.jlawyer.databucket.DataBucketUtils;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

/** Exports cases with the real service, only the data comes from stubs. */
public class HtmlCaseExportTest {

    private final ArchiveFileService service = new ServiceWithoutDatabase();

    @Before
    public void setUp() throws Exception {
        inject("context", fake(SessionContext.class, (Principal) () -> "user"));
        inject("calendarFacade", fake(CalendarServiceLocal.class, new ArrayList<>()));
        inject("securityFacade", fake(SecurityServiceLocal.class, new ArrayList<>()));
        inject("archiveFileFacade", Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{ArchiveFileBeanFacadeLocal.class}, (proxy, method, args) -> {
            ArchiveFileBean result = new ArchiveFileBean((String) args[0]);
            result.setFileNumberMain("1/27");
            result.setName("M\u00fcller <b>& Co</b>");
            Group owner = new Group();
            owner.setId("owner");
            result.setGroup(owner);
            return result;
        }));
    }

    @Test
    public void aCaseIsExportedInItsOwnFolder() throws Exception {
        List<String> names = unzip(service.loadHtmlCaseExport("c1"), null);
        Assert.assertEquals(1, names.stream().map(n -> n.split("/")[0]).distinct().count());
        Assert.assertTrue(names.toString(), names.stream().anyMatch(n -> n.endsWith("/index.html")));
        Assert.assertTrue(names.toString(), names.stream().anyMatch(n -> n.endsWith("Brief.pdf")));
        Assert.assertEquals(0, temporaryFolders());
    }

    @Test
    public void exportsAtTheSameTimeAreNotMixed() throws Exception {
        // the visible folder name only has seconds, a shared folder would contain the cases of both
        for (int i = 0; i < 2; i++) {
            List<String> names = unzip(service.loadHtmlCaseExport(Arrays.asList("c1", "c2")), index -> {
                Assert.assertTrue(index, index.contains("charset=\"utf-8\""));
                Assert.assertTrue(index, index.contains("1/27 - M&uuml;ller &lt;b&gt;&amp; Co&lt;/b&gt;"));
            });
            Assert.assertEquals("two cases and the overview", 3, names.stream().map(n -> n.split("/")[1]).distinct().count());
        }
        Assert.assertEquals(0, temporaryFolders());
    }

    @Test
    public void deniedAccessIsReportedAndLeavesNothingBehind() throws Exception {
        try {
            service.loadHtmlCaseExport("secret");
            Assert.fail();
        } catch (CaseAccessDeniedException expected) {
            Assert.assertEquals(0, temporaryFolders());
        }
        try {
            service.loadHtmlCaseExport(Arrays.asList("c1", "secret"));
            Assert.fail();
        } catch (CaseAccessDeniedException expected) {
            Assert.assertEquals(0, temporaryFolders());
        }
    }

    private interface Check {

        void accept(String index);
    }

    private static List<String> unzip(DataBucket bucket, Check overview) throws Exception {
        try (ZipFile zip = new ZipFile(DataBucketUtils.getLocalFile(bucket))) {
            List<String> names = zip.stream().map(e -> e.getName()).collect(Collectors.toList());
            if (overview != null) {
                String index = names.stream().filter(n -> n.matches("[^/]+/index.html")).findFirst().get();
                overview.accept(new String(zip.getInputStream(zip.getEntry(index)).readAllBytes(), StandardCharsets.UTF_8));
            }
            return names;
        } finally {
            DataBucketUtils.removeLocalFile(bucket);
        }
    }

    private static int temporaryFolders() {
        return new File(System.getProperty("java.io.tmpdir")).list((dir, name) -> name.startsWith("caseexport")).length;
    }

    private static <T> T fake(Class<T> type, Object result) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> method.getReturnType().isInstance(result) ? result : null));
    }

    private void inject(String name, Object value) throws Exception {
        Field f = ArchiveFileService.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(service, value);
    }

    private static class ServiceWithoutDatabase extends ArchiveFileService {

        @Override
        public List<ArchiveFileGroupsBean> getAllowedGroups(ArchiveFileBean archiveFile) {
            // only cases restricted to groups are checked
            return "secret".equals(archiveFile.getId()) ? Collections.singletonList(new ArchiveFileGroupsBean()) : new ArrayList<>();
        }

        @Override
        public List<ArchiveFileAddressesBean> getInvolvementDetailsForCaseUnrestricted(String id) {
            return new ArrayList<>();
        }

        @Override
        public Collection<ArchiveFileDocumentsBean> getDocumentsUnrestricted(String id) {
            ArchiveFileDocumentsBean doc = new ArchiveFileDocumentsBean();
            doc.setId("d");
            doc.setName("Brief.pdf");
            return new ArrayList<>(Collections.singletonList(doc));
        }

        @Override
        public byte[] getDocumentContentUnrestricted(String id) {
            return new byte[]{1};
        }

        @Override
        public List<Invoice> getInvoicesUnrestricted(String id) {
            return new ArrayList<>();
        }

        @Override
        public List<CaseAccountEntry> getAccountEntriesUnrestricted(String id) {
            return new ArrayList<>();
        }

        @Override
        public Collection<ArchiveFileTagsBean> getTagsUnrestricted(String id) {
            return new ArrayList<>();
        }

        @Override
        public ArchiveFileHistoryBean[] getHistoryForArchiveFileUnrestricted(String id) {
            return new ArchiveFileHistoryBean[0];
        }
    }
}
