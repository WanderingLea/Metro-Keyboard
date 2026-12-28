# AI 贡献与社区准则 / AI contribution and community policy

Metro Keyboard 采用 [GPL-3.0-or-later](LICENSE)。维护者参考 [MITNC-1.1 发布说明](https://github.com/the-shop/mitnc/releases/tag/v1.1)和[第 2 条原文](https://github.com/the-shop/mitnc/blob/v1.1/LICENSE)中的 No Capture 原则，制定以下协作准则。它只指导贡献审查和维护者的合作选择，不改变 GPL 授权或[第三方许可](THIRD_PARTY_NOTICES.md)。

Metro Keyboard uses [GPL-3.0-or-later](LICENSE). The maintainers draw on the No Capture principles in the [MITNC-1.1 release](https://github.com/the-shop/mitnc/releases/tag/v1.1) and [Section 2](https://github.com/the-shop/mitnc/blob/v1.1/LICENSE) for contribution review and collaboration decisions. This policy leaves GPL rights and [third-party terms](THIRD_PARTY_NOTICES.md) intact.

## 提交贡献 / Submitting a contribution

- 维护者按实际用途和行为审查贡献。使用哪个模型、编辑器或云平台，本身不构成拒收理由。请检查生成的修改，确认有权提交，并说明测试结果。
- 不属于下述范围的独立贡献者为自己的工作使用第三方 AI 服务时，请将仓库材料的处理限于当前会话的临时推理、短暂提示缓存和法律要求的安全与滥用日志。请勿授权服务商另行留存材料，或用于训练、蒸馏、评测及生成训练数据。
- 维护者可拒绝代表下述主体开展相关活动的提交，或明知为这些活动提供仓库材料的提交。公开托管本身不属于此类行为。若没有公开认定、实际知情或书面通知，维护者尊重善意协作。有疑问时，审查者应说明具体行为和依据，给贡献者澄清的机会。

- Review focuses on conduct and purpose. The choice of model, editor or cloud platform alone never disqualifies a contribution. Review generated changes, check that you can submit them and describe your tests.
- Independent contributors outside the scope below who use an AI service for their own work should limit processing to temporary inference within the session, short-lived prompt caches and legally required security and abuse logs. Please do not authorize separate retention, training, distillation, evaluation or generation of training data from repository materials.
- Maintainers may decline submissions that serve the activities below on behalf of a covered party or knowingly supply repository materials for them. Public hosting alone does not qualify. Reviewers presume good faith absent public designation, actual knowledge or written notice. When raising a concern, identify the conduct and evidence and allow the contributor to clarify.

## 判断依据 / How we assess conduct

先核实同一控制集团是否利用公开的第三方作品，直接或通过基础模型、合成数据，训练、后训练或委托训练通用模型或基础模型。再判断该模型、同系列或后续模型是否存在以下任一行为。

1. **研究限制不对等**。公开版阻止或实质削弱合法科研、软件开发、防御性安全或机器学习研究，而内部版或特许版免受同一限制。
2. **前沿能力仅向特定群体开放**。对外向受邀或特许群体提供通用前沿能力，却没有让公众按公开、非歧视且实际可获得的条件取得实质等价的能力。

First establish whether a group under common control trains, post-trains or commissions a general-purpose or foundation model using public third-party works, including through base models or synthetic data. Then look for either practice in that model, its family or successors.

1. **Unequal research restrictions.** A public version blocks or materially hinders lawful scientific, software, defensive security or machine learning research while an internal or privileged version lacks the same restriction.
2. **Selective access to frontier capabilities.** A group offers general-purpose frontier capabilities externally to selected users while withholding substantially equivalent public access on published, non-discriminatory terms that people can realistically obtain.

对于符合上述条件且不适用下列例外的主体，维护者请求其及代表其运行的爬虫、代理和数据管线停止为自身用途抓取、收集或改写仓库材料，以及利用这些材料训练、蒸馏、评测模型或生成合成数据。此请求保留前述独立用户的临时推理例外。

Where these criteria apply and no exception below applies, maintainers ask the parties concerned and crawlers, agents or pipelines acting for them to refrain from scraping, collecting or modifying repository materials for their own purposes, or using them for training, distillation, evaluation or synthetic data generation. The independent user exception above still applies.

## 范围、例外与复核 / Scope, exceptions and review

- 个人仅在代表相关集团行事时纳入考量。云平台和中介仅涉及为相关模型提供托管、运行、微调、评测、商业分发或训练和评测数据的活动。其他产品、开源团队和无关客户不受牵连。
- 按第 2(b) 条核对例外，包括公开发布不受限制的等价模型权重、必要且范围有限的安全措施、强制法律义务、公开定价与配额、客观的容量候补机制，以及符合条件的单次最长 90 天非商业预发布期。对选择性开放的判断，还须核对内部模型、学术同行评审、单一客户专用模型和特定防御性审查的适用条件。
- 全部触发行为已连续 30 天得到可公开核实的纠正后，恢复正常审查。中介停止相关活动满 30 天，或其服务的主体完成整改，均可恢复正常审查。既往合规贡献不追溯处理。

- Individuals are covered only when acting for the group. For intermediaries, consider only hosting, operating, fine-tuning, evaluating or commercially distributing the affected model or supplying training or evaluation data for it. Unrelated products, open-source teams and customers remain outside scope.
- Check Section 2(b) for exceptions, including unrestricted public release of equivalent weights, narrowly tailored safeguards, binding legal duties, published pricing and quotas, objective capacity queues and one qualifying non-commercial preview of up to 90 days. For selective access, also check the specific conditions for internal models, academic peer review, single-client models and narrow defensive vetting.
- Resume normal review after 30 consecutive days of publicly verifiable correction of all triggering practices. Intermediaries qualify after 30 consecutive days away from the activity or once their principal completes its remedy. Previously compliant contributions remain unaffected.
