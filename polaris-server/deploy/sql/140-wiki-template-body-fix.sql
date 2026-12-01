-- 修复富文本模板正文：章节拍平 + 培训/案例模板只有标题占位符
-- 1) 年度报告、绩效目标、培训资料、案例复盘统一改为 wangEditor 可识别的 h1/h2/p 结构
-- 2) 培训资料/案例复盘补齐章节占位符，不再只有 {{课程名称}}/{{案例名称}}
-- 幂等：每次按固定模板 ID 覆盖 body_template / fields_json；执行前备份原值
CREATE TABLE IF NOT EXISTS `polaris_wiki`.`bak_140_template_body` AS
SELECT `id`, `name`, `body_template`, `fields_json`, `updated_at`
  FROM `polaris_wiki`.`wiki_template`
 WHERE `id` IN (30013, 30014, 30015, 30016);

UPDATE `polaris_wiki`.`wiki_template`
   SET `fields_json`='["述职人","所属部门","述职年度","岗位","年度工作概述","重点工作与成果","能力成长与学习","不足与改进","下一年度规划"]',
       `body_template`='<h1>年度述职报告（年报）</h1><p><strong>述职人：</strong>{{述职人}}</p><p><strong>所属部门：</strong>{{所属部门}}</p><p><strong>述职年度：</strong>{{述职年度}}</p><p><strong>岗位：</strong>{{岗位}}</p><h2>一、年度工作概述</h2><p>{{年度工作概述}}</p><h2>二、重点工作与成果</h2><p>{{重点工作与成果}}</p><h2>三、能力成长与学习</h2><p>{{能力成长与学习}}</p><h2>四、不足与改进</h2><p>{{不足与改进}}</p><h2>五、下一年度规划</h2><p>{{下一年度规划}}</p>',
       `updated_at`=NOW()
 WHERE `id`=30013 AND `deleted`=0;

UPDATE `polaris_wiki`.`wiki_template`
   SET `fields_json`='["目标人","所属部门","岗位","考核周期","目标概述","核心绩效目标","关键举措与行动计划","衡量标准与关键指标","所需支持与风险应对","复盘与改进安排"]',
       `body_template`='<h1>个人绩效目标（{{考核周期}}）</h1><p><strong>目标人：</strong>{{目标人}}</p><p><strong>所属部门：</strong>{{所属部门}}</p><p><strong>岗位：</strong>{{岗位}}</p><p><strong>考核周期：</strong>{{考核周期}}</p><h2>一、目标概述</h2><p>{{目标概述}}</p><h2>二、核心绩效目标</h2><p>{{核心绩效目标}}</p><h2>三、关键举措与行动计划</h2><p>{{关键举措与行动计划}}</p><h2>四、衡量标准与关键指标</h2><p>{{衡量标准与关键指标}}</p><h2>五、所需支持与风险应对</h2><p>{{所需支持与风险应对}}</p><h2>六、复盘与改进安排</h2><p>{{复盘与改进安排}}</p>',
       `updated_at`=NOW()
 WHERE `id`=30014 AND `deleted`=0;

UPDATE `polaris_wiki`.`wiki_template`
   SET `fields_json`='["课程名称","培训目标","课程大纲","实操要点","总结与落地"]',
       `body_template`='<h1>{{课程名称}}</h1><h2>一、培训目标</h2><p>{{培训目标}}</p><h2>二、课程大纲</h2><p>{{课程大纲}}</p><h2>三、实操要点</h2><p>{{实操要点}}</p><h2>四、总结与落地</h2><p>{{总结与落地}}</p>',
       `updated_at`=NOW()
 WHERE `id`=30015 AND `deleted`=0;

UPDATE `polaris_wiki`.`wiki_template`
   SET `fields_json`='["案例名称","项目背景","问题与挑战","解决过程","结果与数据","经验沉淀"]',
       `body_template`='<h1>{{案例名称}}</h1><h2>一、项目背景</h2><p>{{项目背景}}</p><h2>二、问题与挑战</h2><p>{{问题与挑战}}</p><h2>三、解决过程</h2><p>{{解决过程}}</p><h2>四、结果与数据</h2><p>{{结果与数据}}</p><h2>五、经验沉淀</h2><p>{{经验沉淀}}</p>',
       `updated_at`=NOW()
 WHERE `id`=30016 AND `deleted`=0;

SELECT `id`, `name`, `body_template` FROM `polaris_wiki`.`wiki_template`
 WHERE `id` IN (30013, 30014, 30015, 30016) AND `deleted`=0;
