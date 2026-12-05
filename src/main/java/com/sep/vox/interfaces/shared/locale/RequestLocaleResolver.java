package com.sep.vox.interfaces.shared.locale;

import com.sep.vox.application.port.output.UserContextPort;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.context.i18n.LocaleContext;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.LocaleContextResolver;

@Component("localeResolver")
@RequiredArgsConstructor
public class RequestLocaleResolver implements LocaleContextResolver {

    private static final String RESOLVED_LOCALE_ATTRIBUTE = RequestLocaleResolver.class.getName() + ".LOCALE";

    private final UserContextPort userContextPort;

    @Override
    public Locale resolveLocale(HttpServletRequest request) {
        return resolveLocaleContext(request).getLocale();
    }

    @Override
    public LocaleContext resolveLocaleContext(HttpServletRequest request) {
        return () -> resolveOncePerRequest(request);
    }

    @Override
    public void setLocale(HttpServletRequest request, HttpServletResponse response, Locale locale) {
        throw new UnsupportedOperationException("The request locale is derived and never settable");
    }

    @Override
    public void setLocaleContext(HttpServletRequest request, HttpServletResponse response,
            LocaleContext localeContext) {
        throw new UnsupportedOperationException("The request locale is derived and never settable");
    }

    private Locale resolveOncePerRequest(HttpServletRequest request) {
        Object cached = request.getAttribute(RESOLVED_LOCALE_ATTRIBUTE);
        if (cached instanceof Locale locale) {
            return locale;
        }
        Locale resolved = userContextPort.findCurrentPreferredLanguage()
                .flatMap(SupportedLocales::fromCode)
                .or(() -> SupportedLocales.fromAcceptLanguage(request.getHeader("Accept-Language")))
                .orElse(SupportedLocales.DEFAULT);
        request.setAttribute(RESOLVED_LOCALE_ATTRIBUTE, resolved);
        return resolved;
    }
}
