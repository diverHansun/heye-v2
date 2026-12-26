package cn.heye.controller;

import cn.heye.exception.BusinessException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.util.NumberUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.util.Map;

@ControllerAdvice
class GlobalExceptionHandler {
    @ExceptionHandler(BusinessException.class)
    public ModelAndView handle(
            BusinessException error,
            HttpServletRequest request,
            HttpServletResponse response,
            RedirectAttributes flash)
            throws IOException {
        String path =
                switch (error.reason()) {
                    case FORBIDDEN, NOT_FOUND -> null;
                    case REGISTRATION -> "/register";
                    case FARM_PROFILE ->
                            request.isUserInRole("ADMIN") ? "/admin/farmers" : "/farmer/profile";
                    case TRACE -> "/trace";
                    case PRODUCT -> {
                        var variables =
                                (Map<?, ?>)
                                        request.getAttribute(
                                                HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
                        Object id = variables.get("id");
                        yield id == null
                                ? "/manage/new"
                                : "/manage/items/"
                                        + NumberUtils.parseNumber(id.toString(), Long.class);
                    }
                    case CART -> "/cart";
                    case SHIPPING -> "/checkout";
                    case ORDER -> "/orders";
                    case SHIPMENT -> "/manage/orders";
                    case ALREADY_REVIEWED -> "/reviews";
                    case REVIEW_CONTENT -> "/reviews/new?line=" + error.subjectId();
                };
        if (path == null) {
            response.sendError(error.reason() == BusinessException.Reason.FORBIDDEN ? 403 : 404);
            return new ModelAndView();
        }
        flash.addFlashAttribute("warning", error.getMessage());
        return new ModelAndView("redirect:" + path);
    }
}
