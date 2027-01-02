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
package org.jlawyer.io.rest.v1;

import org.jlawyer.io.rest.v2.CasesEndpointV2;
import java.util.HashSet;
import java.util.Set;
import javax.ws.rs.ApplicationPath;
import javax.ws.rs.core.Application;
import org.jlawyer.io.rest.v2.ContactsEndpointV2;
import org.jlawyer.io.rest.v3.CasesEndpointV3;
import org.jlawyer.io.rest.v4.CalendarEndpointV4;
import org.jlawyer.io.rest.v4.CasesEndpointV4;
import org.jlawyer.io.rest.v5.CasesEndpointV5;
import org.jlawyer.io.rest.v5.ContactsEndpointV5;
import org.jlawyer.io.rest.v6.CasesEndpointV6;
import org.jlawyer.io.rest.v6.DataBucketEndpointV6;
import org.jlawyer.io.rest.v6.SecurityEndpointV6;
import org.jlawyer.io.rest.v6.TemplatesEndpointV6;
import org.jlawyer.io.rest.v7.AdministrationEndpointV7;
import org.jlawyer.io.rest.v7.CasesEndpointV7;
import org.jlawyer.io.rest.v7.ContactsEndpointV7;
import org.jlawyer.io.rest.v7.ConfigurationEndpointV7;
import org.jlawyer.io.rest.v7.InvoicesEndpointV7;
import org.jlawyer.io.rest.v7.MessagingEndpointV7;
import org.jlawyer.io.rest.v7.ReportsEndpointV7;
import org.jlawyer.io.rest.v7.EmailEndpointV7;
import org.jlawyer.io.rest.v7.WebHooksEndpointV7;
import org.jlawyer.io.rest.v8.AuthenticationEndpointV8;
import org.jlawyer.io.rest.v8.BeaEndpointV8;
import org.jlawyer.io.rest.v8.CalendarEndpointV8;
import org.jlawyer.io.rest.v8.CasesEndpointV8;
import org.jlawyer.io.rest.v8.ConfigurationEndpointV8;
import org.jlawyer.io.rest.v8.ContactsEndpointV8;
import org.jlawyer.io.rest.v8.PaymentsEndpointV8;
import org.jlawyer.io.rest.v8.SearchEndpointV8;
import org.jlawyer.io.rest.v8.TimesheetsEndpointV8;
import org.jlawyer.io.rest.v8.ProfileEndpointV8;
import org.jlawyer.io.rest.v8.AssistantEndpointV8;
import org.jlawyer.io.rest.v8.DocumentsBinEndpointV8;

@ApplicationPath("/rest")
public class EndpointServiceLocator extends Application
{
    @Override
    public Set<Class<?>> getClasses()
    {
        Set<Class<?>> s = new HashSet<>();
        s.add(SecurityEndpointV1.class);
        s.add(CasesEndpointV1.class);
        s.add(CasesEndpointV2.class);
        s.add(CasesEndpointV3.class);
        s.add(CasesEndpointV4.class);
        s.add(ContactsEndpointV1.class);
        s.add(ContactsEndpointV2.class);
        s.add(FormsEndpointV1.class);
        s.add(CalendarEndpointV4.class);
        s.add(CasesEndpointV5.class);
        s.add(ContactsEndpointV5.class);
        s.add(CasesEndpointV6.class);
        s.add(SecurityEndpointV6.class);
        s.add(DataBucketEndpointV6.class);
        s.add(TemplatesEndpointV6.class);
        s.add(ConfigurationEndpointV7.class);
        s.add(CasesEndpointV7.class);
        s.add(ContactsEndpointV7.class);
        s.add(MessagingEndpointV7.class);
        s.add(AdministrationEndpointV7.class);
        s.add(WebHooksEndpointV7.class);
        s.add(InvoicesEndpointV7.class);
        s.add(ReportsEndpointV7.class);
        s.add(EmailEndpointV7.class);
        s.add(org.jlawyer.io.rest.v7.DunningEndpointV7.class);
        s.add(org.jlawyer.io.rest.tools.RestExceptionMapper.class);
        s.add(AssistantEndpointV8.class);
        s.add(DocumentsBinEndpointV8.class);
        s.add(org.jlawyer.io.rest.v8.DropscanEndpointV8.class);
        s.add(AuthenticationEndpointV8.class);
        s.add(BeaEndpointV8.class);
        s.add(CalendarEndpointV8.class);
        s.add(CasesEndpointV8.class);
        s.add(ConfigurationEndpointV8.class);
        s.add(ContactsEndpointV8.class);
        s.add(org.jlawyer.io.rest.v8.OfficeEndpointV8.class);
        s.add(org.jlawyer.io.rest.v8.WopiEndpoint.class);
        s.add(PaymentsEndpointV8.class);
        s.add(ProfileEndpointV8.class);
        s.add(SearchEndpointV8.class);
        s.add(TimesheetsEndpointV8.class);
        s.add(org.jlawyer.io.rest.v8.EnforcementEndpointV8.class);
        s.add(org.jlawyer.io.rest.v8.ClaimLedgerEndpointV8.class);
        s.add(org.jlawyer.io.rest.v8.TemplatesEndpointV8.class);
        s.add(org.jlawyer.io.rest.v8.EmailEndpointV8.class);
        s.add(org.jlawyer.io.rest.v8.NotificationsEndpointV8.class);
        s.add(org.jlawyer.io.rest.v8.TemplateFilesEndpointV8.class);
        s.add(org.jlawyer.io.rest.v8.PdfEndpointV8.class);
        s.add(org.jlawyer.io.rest.v8.ExportEndpointV8.class);
        return s;
    }
}
