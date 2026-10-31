package org.backend.support.controller;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.DeserializationFeature;
import org.backend.support.config.SupportEnabled;
import org.backend.support.dto.SupportRequests;
import org.backend.support.exception.SupportException;
import org.springframework.core.MethodParameter;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;
import java.io.*;
import java.lang.reflect.Type;
import java.util.*;

/** Strict types/unknown and duplicate fields only for support request bodies, without changing the global ObjectMapper. */
@ControllerAdvice(basePackages="org.backend.support.controller")
@SupportEnabled
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SupportJsonGuard extends RequestBodyAdviceAdapter {
    private final ObjectMapper parser;
    public SupportJsonGuard(ObjectMapper mapper) { parser=mapper.copy().enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS); }
    @Override
    public boolean supports(MethodParameter parameter,Type targetType,Class<? extends HttpMessageConverter<?>> converter) {
        return parameter.getParameterType().getEnclosingClass()==SupportRequests.class;
    }
    @Override
    public HttpInputMessage beforeBodyRead(HttpInputMessage input,MethodParameter parameter,Type targetType,Class<? extends HttpMessageConverter<?>> converter) throws IOException {
        byte[] bytes=input.getBody().readNBytes(32769);
        if(bytes.length>32768) throw SupportException.badInput("Nội dung yêu cầu hỗ trợ quá lớn");
        final JsonNode root;
        try { root=parser.readTree(bytes); } catch(IOException ex) { throw SupportException.badInput("JSON không hợp lệ hoặc có trường trùng"); }
        if(root==null||!root.isObject()) throw SupportException.badInput("Body phải là một JSON object");
        var fields=new HashMap<String,Class<?>>();
        for(var component:parameter.getParameterType().getRecordComponents()) fields.put(component.getName(),component.getType());
        var names=root.fieldNames();
        while(names.hasNext()) {
            String name=names.next();Class<?> type=fields.get(name);JsonNode value=root.get(name);
            if(type==null) throw SupportException.badInput("Body có trường không được hỗ trợ");
            if(value.isNull()) continue; // constructors/validation reject null required fields.
            if(type==Long.class) {
                if(!value.isIntegralNumber()||!value.canConvertToLong()) throw SupportException.badInput("Phiên bản phải là số nguyên");
            } else if(!value.isTextual()) throw SupportException.badInput("Các trường ID/nội dung phải là chuỗi đúng định dạng");
            if(type==UUID.class) {
                try { if(!UUID.fromString(value.textValue()).toString().equalsIgnoreCase(value.textValue())) throw new IllegalArgumentException(); }
                catch(IllegalArgumentException ex) { throw SupportException.badInput("commandId phải là UUID đầy đủ"); }
            }
        }
        return new HttpInputMessage() {
            public org.springframework.http.HttpHeaders getHeaders() { return input.getHeaders(); }
            public InputStream getBody() { return new ByteArrayInputStream(bytes); }
        };
    }
}
