package ATS.rbac;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

/**
 * Bộ kiểm tra quyền ở phía SERVER cho mọi request vào Controller
 * (tương đương PermissionRequirement + PermissionHandler ở mục 4.4 tài liệu).
 * <ol>
 *   <li>Authentication đã được JwtAuthFilter làm trước (biết "bạn là ai").</li>
 *   <li>Xác định Permission cần có: ưu tiên {@link RequirePermission} trên method/class,
 *       nếu không có thì tra {@link EndpointPermissionRegistry} theo route.</li>
 *   <li>Hỏi {@link PermissionService} (đọc DB) xem user có Permission đó không -> 403 nếu không.</li>
 * </ol>
 * Lưu ý: đây là kiểm tra mức Role/Permission. Kiểm tra mức bản ghi (row-level — recruiter chỉ thấy
 * JD/CV của chính mình) vẫn do các service cũ đảm nhiệm qua tham số userId (mục 5.3).
 */
@Slf4j
@Component
public class PermissionInterceptor implements HandlerInterceptor {

    private final PermissionService permissionService;
    private final EndpointPermissionRegistry registry;

    public PermissionInterceptor(PermissionService permissionService, EndpointPermissionRegistry registry) {
        this.permissionService = permissionService;
        this.registry = registry;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod method)) return true;

        String required = requiredPermission(request, method);
        if (required == null) return true; // route không cần Permission riêng (chỉ cần đăng nhập/công khai)

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Bạn cần đăng nhập");
        }
        if (!permissionService.userHasPermission(auth.getName(), required)) {
            log.warn("RBAC từ chối {} {} của user {} (thiếu quyền {})",
                    request.getMethod(), request.getRequestURI(), auth.getName(), required);
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Bạn không có quyền thực hiện thao tác này (cần quyền: " + required + ")");
        }
        return true;
    }

    String requiredPermission(HttpServletRequest request, HandlerMethod method) {
        RequirePermission onMethod = AnnotatedElementUtils.findMergedAnnotation(method.getMethod(), RequirePermission.class);
        if (onMethod != null) return onMethod.value();
        RequirePermission onClass = AnnotatedElementUtils.findMergedAnnotation(method.getBeanType(), RequirePermission.class);
        if (onClass != null) return onClass.value();

        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        return pattern == null ? null : registry.find(request.getMethod(), pattern.toString());
    }
}
