package com.sep.vox.interfaces.grpc.locale;

import java.util.Locale;

import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.grpc.server.GlobalServerInterceptor;
import org.springframework.stereotype.Component;

import com.sep.vox.interfaces.shared.locale.SupportedLocales;

import io.grpc.ForwardingServerCall.SimpleForwardingServerCall;
import io.grpc.ForwardingServerCallListener.SimpleForwardingServerCallListener;
import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCall.Listener;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;

@Component
@GlobalServerInterceptor
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GrpcLocaleServerInterceptor implements ServerInterceptor {

    static final Metadata.Key<String> LANGUAGE_KEY =
            Metadata.Key.of("accept-language", Metadata.ASCII_STRING_MARSHALLER);

    @Override
    public <ReqT, RespT> Listener<ReqT> interceptCall(
            ServerCall<ReqT, RespT> call, Metadata headers, ServerCallHandler<ReqT, RespT> next) {
        Locale callLocale = SupportedLocales.fromAcceptLanguage(headers.get(LANGUAGE_KEY))
                .orElse(SupportedLocales.DEFAULT);

        ServerCall<ReqT, RespT> localisedCall = new SimpleForwardingServerCall<>(call) {
            @Override
            public void close(Status status, Metadata trailers) {
                runWithLocale(callLocale, () -> super.close(status, trailers));
            }
        };

        Listener<ReqT> delegate = startCallWithLocale(callLocale, next, localisedCall, headers);
        return new LocaleBoundListener<>(delegate, callLocale);
    }

    private static final class LocaleBoundListener<ReqT> extends SimpleForwardingServerCallListener<ReqT> {
        private final Locale callLocale;

        LocaleBoundListener(Listener<ReqT> delegate, Locale callLocale) {
            super(delegate);
            this.callLocale = callLocale;
        }

        @Override
        public void onMessage(ReqT message) {
            runWithLocale(callLocale, () -> super.onMessage(message));
        }

        @Override
        public void onHalfClose() {
            runWithLocale(callLocale, super::onHalfClose);
        }

        @Override
        public void onReady() {
            runWithLocale(callLocale, super::onReady);
        }

        @Override
        public void onCancel() {
            runWithLocale(callLocale, super::onCancel);
        }

        @Override
        public void onComplete() {
            runWithLocale(callLocale, super::onComplete);
        }
    }

    private <ReqT, RespT> Listener<ReqT> startCallWithLocale(
            Locale callLocale, ServerCallHandler<ReqT, RespT> next,
            ServerCall<ReqT, RespT> call, Metadata headers) {
        LocaleContext previous = LocaleContextHolder.getLocaleContext();
        LocaleContextHolder.setLocale(callLocale);
        try {
            return next.startCall(call, headers);
        } finally {
            LocaleContextHolder.setLocaleContext(previous);
        }
    }

    private static void runWithLocale(Locale callLocale, Runnable action) {
        LocaleContext previous = LocaleContextHolder.getLocaleContext();
        LocaleContextHolder.setLocale(callLocale);
        try {
            action.run();
        } finally {
            LocaleContextHolder.setLocaleContext(previous);
        }
    }
}
