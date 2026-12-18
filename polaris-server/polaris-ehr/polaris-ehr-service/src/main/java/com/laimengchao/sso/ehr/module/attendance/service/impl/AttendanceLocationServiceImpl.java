package com.laimengchao.sso.ehr.module.attendance.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laimengchao.sso.common.BizException;
import com.laimengchao.sso.common.ErrorCode;
import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.SecurityUser;
import com.laimengchao.sso.common.security.SecurityUtils;
import com.laimengchao.sso.ehr.common.EhrErrorCode;
import com.laimengchao.sso.ehr.module.attendance.dto.AttendanceLocationRequest;
import com.laimengchao.sso.ehr.module.attendance.entity.AttendanceLocation;
import com.laimengchao.sso.ehr.module.attendance.mapper.AttendanceLocationMapper;
import com.laimengchao.sso.ehr.module.attendance.service.AttendanceLocationService;
import com.laimengchao.sso.ehr.module.attendance.vo.AttendanceLocationVO;
import com.laimengchao.sso.ehr.module.attendance.vo.AttendancePunchConfigVO;
import com.laimengchao.sso.ehr.module.employee.entity.Employee;
import com.laimengchao.sso.ehr.module.employee.mapper.EmployeeMapper;
import com.laimengchao.sso.ehr.module.leave.service.LeaveCityPolicyService;
import com.laimengchao.sso.ehr.module.org.entity.OrgNode;
import com.laimengchao.sso.ehr.module.org.mapper.OrgNodeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** 打卡地点配置实现：城市跟随 EHR 组织继承口径，定位判定用 Haversine 直线距离，任一点命中即在范围内。 */
@Service
@RequiredArgsConstructor
public class AttendanceLocationServiceImpl implements AttendanceLocationService {

    private static final double EARTH_RADIUS_METERS = 6371000D;

    private final AttendanceLocationMapper mapper;
    private final EmployeeMapper employeeMapper;
    private final OrgNodeMapper orgMapper;
    private final LeaveCityPolicyService leaveCityPolicyService;

    @Override
    public R.Page<AttendanceLocationVO> page(String city, String keyword, Long orgId, Long employeeId,
                                             int page, int size) {
        LambdaQueryWrapper<AttendanceLocation> w = new LambdaQueryWrapper<>();
        if (city != null && !city.isBlank()) w.eq(AttendanceLocation::getCity, city.trim());
        if (orgId != null) w.eq(AttendanceLocation::getOrgId, orgId);
        if (employeeId != null) w.apply("FIND_IN_SET({0}, employee_ids) > 0", employeeId);
        if (keyword != null && !keyword.isBlank()) {
            String k = keyword.trim();
            w.and(x -> x.like(AttendanceLocation::getCity, k)
                    .or().like(AttendanceLocation::getLocationName, k)
                    .or().like(AttendanceLocation::getAddress, k));
        }
        w.orderByAsc(AttendanceLocation::getCity).orderByDesc(AttendanceLocation::getId);
        Page<AttendanceLocation> ip = mapper.selectPage(new Page<>(page, Math.min(size, 200)), w);
        List<AttendanceLocationVO> rows = ip.getRecords().stream()
                .map(this::vo).collect(Collectors.toList());
        return R.Page.of(rows, ip.getTotal());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AttendanceLocationVO save(AttendanceLocationRequest req) {
        if (req == null) throw new BizException(ErrorCode.PARAM_ERROR, "配置不能为空");
        String city = nvl(req.getCity()).trim();
        String name = nvl(req.getLocationName()).trim();
        if (city.isEmpty()) throw new BizException(ErrorCode.PARAM_ERROR, "城市必填");
        Set<Long> employeeIds = normalizeEmployeeIds(req.getEmployeeIds());
        if (req.getOrgId() != null && !employeeIds.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "部门与个人打卡点只能二选一");
        }
        if (req.getOrgId() != null && orgMapper.selectById(req.getOrgId()) == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "部门不存在");
        }
        if (!employeeIds.isEmpty()) {
            List<Employee> employees = employeeMapper.selectBatchIds(employeeIds);
            if (employees.size() != employeeIds.size()) {
                throw new BizException(ErrorCode.NOT_FOUND, "所选员工不存在");
            }
        }
        if (name.isEmpty()) throw new BizException(ErrorCode.PARAM_ERROR, "打卡地点名称必填");
        if (req.getLongitude() == null || req.getLatitude() == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "经纬度必填");
        }
        if (req.getRadiusMeters() == null || req.getRadiusMeters() <= 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "打卡范围必须大于 0 米");
        }
        AttendanceLocation location = req.getId() == null ? null : mapper.selectById(req.getId());
        if (req.getId() != null && location == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "打卡地点配置不存在");
        }
        boolean create = location == null;
        if (create) {
            location = new AttendanceLocation();
            location.setBuiltin(0);
        }
        location.setCity(city);
        location.setOrgId(req.getOrgId());
        location.setEmployeeIds(joinEmployeeIds(employeeIds));
        location.setLocationName(name);
        location.setAddress(nvl(req.getAddress()));
        location.setLongitude(req.getLongitude());
        location.setLatitude(req.getLatitude());
        location.setRadiusMeters(req.getRadiusMeters());
        location.setAllowFieldwork(Boolean.TRUE.equals(req.getAllowFieldwork()) ? 1 : 0);
        location.setEnabled(req.getEnabled() == null || req.getEnabled() ? 1 : 0);
        location.setRemark(nvl(req.getRemark()));
        if (create) mapper.insert(location); else mapper.updateById(location);
        return vo(location);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        AttendanceLocation row = id == null ? null : mapper.selectById(id);
        if (row == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "打卡地点配置不存在");
        }
        if (Integer.valueOf(1).equals(row.getBuiltin())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "内置默认打卡点不允许删除，可编辑坐标与范围");
        }
        mapper.deleteById(id);
    }

    @Override
    public AttendancePunchConfigVO current(BigDecimal longitude, BigDecimal latitude) {
        SecurityUser user = SecurityUtils.currentUser().orElseThrow();
        Employee emp = employeeMapper.selectOne(new LambdaQueryWrapper<Employee>()
                .eq(Employee::getAccountId, user.getAccountId()).last("limit 1"));
        if (emp == null) throw new BizException(EhrErrorCode.EMP_NOT_FOUND, "当前账号未绑定员工档案");
        String city = leaveCityPolicyService.cityOf(emp);

        // 个人维度优先：给具体员工配置的办公点覆盖部门/城市默认点。
        List<AttendanceLocation> personRows = enabledPersonRows(emp.getId(), city);
        if (!personRows.isEmpty()) {
            return buildConfig(personRows, city, null, emp.getId(), longitude, latitude);
        }
        // 部门维度：员工所在部门 → 祖先部门（由近到远）；同一部门的多条配置一起参与距离判定。
        for (Long orgId : orgChain(emp.getOrgId())) {
            List<AttendanceLocation> rows = enabledRows(orgId, null);
            if (!rows.isEmpty()) return buildConfig(rows, city, orgId, null, longitude, latitude);
        }
        // 未配置个人/部门打卡点：回退到部门所在城市的默认点（294 初始化的 4 条内置记录）。
        return buildConfig(enabledRows(null, city), city, null, null, longitude, latitude);
    }

    @Override
    public AttendancePunchConfigVO config(String city, BigDecimal longitude, BigDecimal latitude) {
        return buildConfig(enabledRows(null, city), city, null, null, longitude, latitude);
    }

    /** 员工部门 + 祖先节点 ID，按 depth 倒序（离员工最近的部门优先）。 */
    private List<Long> orgChain(Long orgId) {
        if (orgId == null) return List.of();
        OrgNode self = orgMapper.selectById(orgId);
        if (self == null) return List.of();
        List<Long> ids = new ArrayList<>();
        if (self.getPath() != null && !self.getPath().isBlank()) {
            for (String part : self.getPath().split("/")) {
                try {
                    ids.add(Long.parseLong(part.trim()));
                } catch (NumberFormatException ignored) {
                    // path 里的脏数据直接跳过
                }
            }
        }
        if (!ids.contains(orgId)) ids.add(orgId);
        List<OrgNode> nodes = orgMapper.selectBatchIds(ids);
        nodes.sort(Comparator.comparingInt((OrgNode n) -> nvl(n.getDepth())).reversed());
        return nodes.stream().map(OrgNode::getId).collect(Collectors.toList());
    }

    /** 取启用配置：orgId 非空按部门；orgId 为空按城市默认点（org_id IS NULL）。 */
    private List<AttendanceLocation> enabledRows(Long orgId, String city) {
        LambdaQueryWrapper<AttendanceLocation> w = new LambdaQueryWrapper<AttendanceLocation>()
                .eq(AttendanceLocation::getEnabled, 1);
        if (orgId != null) {
            w.eq(AttendanceLocation::getOrgId, orgId);
        } else {
            if (city == null || city.isBlank()) return List.of();
            w.isNull(AttendanceLocation::getOrgId).eq(AttendanceLocation::getCity, city.trim())
                    .isNull(AttendanceLocation::getEmployeeIds);
        }
        return mapper.selectList(w.orderByAsc(AttendanceLocation::getId));
    }

    /** 取指定员工、指定城市的人员维度启用配置（含该员工的任意人员打卡点）。 */
    private List<AttendanceLocation> enabledPersonRows(Long employeeId, String city) {
        if (employeeId == null || city == null || city.isBlank()) return List.of();
        LambdaQueryWrapper<AttendanceLocation> w = new LambdaQueryWrapper<AttendanceLocation>()
                .eq(AttendanceLocation::getEnabled, 1)
                .eq(AttendanceLocation::getCity, city.trim())
                .isNotNull(AttendanceLocation::getEmployeeIds)
                .ne(AttendanceLocation::getEmployeeIds, "")
                .orderByAsc(AttendanceLocation::getId);
        return mapper.selectList(w).stream()
                .filter(row -> containsEmployee(row.getEmployeeIds(), employeeId))
                .collect(Collectors.toList());
    }

    private AttendancePunchConfigVO buildConfig(List<AttendanceLocation> rows, String city, Long orgId,
                                                Long employeeId, BigDecimal longitude, BigDecimal latitude) {
        AttendancePunchConfigVO vo = new AttendancePunchConfigVO();
        vo.setCity(nvl(city));
        vo.setOrgId(orgId == null ? null : String.valueOf(orgId));
        vo.setOrgName(orgId == null ? null : orgName(orgId));
        vo.setEmployeeId(employeeId == null ? null : String.valueOf(employeeId));
        vo.setSource(employeeId != null ? "EMPLOYEE" : orgId == null ? "CITY" : "DEPT");
        vo.setConfigured(!rows.isEmpty());
        if (rows.isEmpty()) return vo;
        vo.setAllowFieldwork(rows.stream().anyMatch(r -> Integer.valueOf(1).equals(r.getAllowFieldwork())));
        if (longitude == null || latitude == null) return vo;

        // 任一点命中即在范围内：每个打卡点用各自的半径判定，不能只拿最近点的半径一锤定音。
        // 展示优先取「命中的点里距离最近」的那个，与实际打卡落点一致；都没命中时展示最近点，
        // 供前端提示「距最近办公点 X 米」。
        AttendanceLocation nearest = null;
        int nearestDistance = Integer.MAX_VALUE;
        AttendanceLocation matched = null;
        int matchedDistance = Integer.MAX_VALUE;
        for (AttendanceLocation row : rows) {
            if (row.getLongitude() == null || row.getLatitude() == null) continue;
            int distance = distanceMeters(latitude.doubleValue(), longitude.doubleValue(),
                    row.getLatitude().doubleValue(), row.getLongitude().doubleValue());
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = row;
            }
            if (distance <= nvl(row.getRadiusMeters()) && distance < matchedDistance) {
                matchedDistance = distance;
                matched = row;
            }
        }
        if (nearest == null) return vo;
        AttendanceLocation shown = matched == null ? nearest : matched;
        vo.setDistanceMeters(matched == null ? nearestDistance : matchedDistance);
        vo.setLocationName(shown.getLocationName());
        vo.setAddress(shown.getAddress());
        vo.setLongitude(shown.getLongitude());
        vo.setLatitude(shown.getLatitude());
        vo.setRadiusMeters(shown.getRadiusMeters());
        vo.setWithinRange(matched != null);
        return vo;
    }

    private String orgName(Long orgId) {
        if (orgId == null) return null;
        OrgNode node = orgMapper.selectById(orgId);
        return node == null ? null : node.getName();
    }

    /** Haversine 直线距离（米）；用于判断移动打卡是否在配置范围内。 */
    static int distanceMeters(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return (int) Math.round(EARTH_RADIUS_METERS * c);
    }

    /** 员工 ID 去重、过滤空值并保持前端选择顺序。 */
    private Set<Long> normalizeEmployeeIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) return new LinkedHashSet<>();
        Set<Long> result = new LinkedHashSet<>();
        for (Long id : ids) {
            if (id != null) result.add(id);
        }
        return result;
    }

    private String joinEmployeeIds(Set<Long> ids) {
        if (ids == null || ids.isEmpty()) return null;
        return ids.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    private List<Long> parseEmployeeIds(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        Set<Long> ids = new LinkedHashSet<>();
        for (String part : raw.split(",")) {
            try {
                ids.add(Long.parseLong(part.trim()));
            } catch (NumberFormatException ignored) {
                // 历史脏数据直接跳过
            }
        }
        return new ArrayList<>(ids);
    }

    private boolean containsEmployee(String raw, Long employeeId) {
        if (employeeId == null) return false;
        for (Long id : parseEmployeeIds(raw)) {
            if (employeeId.equals(id)) return true;
        }
        return false;
    }

    private List<String> employeeNames(List<Long> ids) {
        if (ids.isEmpty()) return List.of();
        List<Employee> employees = employeeMapper.selectBatchIds(ids);
        java.util.Map<Long, String> names = employees.stream()
                .collect(Collectors.toMap(Employee::getId, Employee::getName, (a, b) -> a));
        return ids.stream().map(id -> names.getOrDefault(id, "")).collect(Collectors.toList());
    }

    private AttendanceLocationVO vo(AttendanceLocation c) {
        AttendanceLocationVO vo = new AttendanceLocationVO();
        vo.setId(String.valueOf(c.getId()));
        vo.setCity(c.getCity());
        vo.setOrgId(c.getOrgId() == null ? null : String.valueOf(c.getOrgId()));
        vo.setOrgName(orgName(c.getOrgId()));
        List<Long> ids = parseEmployeeIds(c.getEmployeeIds());
        vo.setEmployeeIds(ids.stream().map(String::valueOf).collect(Collectors.toList()));
        vo.setEmployeeNames(employeeNames(ids));
        vo.setBuiltin(Integer.valueOf(1).equals(c.getBuiltin()));
        vo.setLocationName(c.getLocationName());
        vo.setAddress(c.getAddress());
        vo.setLongitude(c.getLongitude());
        vo.setLatitude(c.getLatitude());
        vo.setRadiusMeters(c.getRadiusMeters());
        vo.setAllowFieldwork(Integer.valueOf(1).equals(c.getAllowFieldwork()));
        vo.setEnabled(Integer.valueOf(1).equals(c.getEnabled()));
        vo.setRemark(c.getRemark());
        return vo;
    }

    private static int nvl(Integer v) {
        return v == null ? 0 : v;
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }
}
