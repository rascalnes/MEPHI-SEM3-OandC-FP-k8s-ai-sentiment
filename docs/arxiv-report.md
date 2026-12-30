# Аналитический отчёт: тенденции ИИ и контейнеризации в Kubernetes

## 1. Введение

Отчёт подготовлен в рамках итогового проекта по дисциплине «Оркестрация
контейнеров». Цель — проанализировать ключевые тенденции в области ИИ
и контейнеризации на основе статей arxiv.org.

**Период поиска:** 2024–2026. В связи с ограниченностью публикаций по узкой
тематике (Kubernetes + RL + serverless + контейнеризация ML) включены
ближайшие доступные работы 2026 г. — они отражают актуальное состояние
исследований на момент выполнения проекта.

**Методология.** Поиск на arxiv.org по запросам:
- `"Kubernetes" "reinforcement learning"` — 35 результатов;
- `"serverless" "Kubernetes"` — 34 результата;
- `"containerization" "machine learning"` — 76 результатов;
- `"reinforcement learning" "scheduling"` — 1 676 результатов.

**Критерии отбора:** (1) релевантность Kubernetes / контейнеризации / AI;
(2) наличие эмпирических результатов или системы; (3) покрытие трёх тем
задания: ИИ-оптимизация ресурсов, бессерверный ИИ в Kubernetes, RL для
планирования задач; (4) доступность полного текста (PDF).

**Отобрано 5 статей** (3 основные + 2 дополнительные), покрывающих все
три темы задания.

---

## 2. Обзор статей

### Статья 1: Adaptive Warm-State Retention for Serverless Cold-Start Mitigation: Treating Keep-Alive Time as an Online Control Parameter
**arXiv:** 2611.28306 [cs.DC], 20 November 2026
**Авторы:** Sanjeet Raj Pandey, Axel Küpper
**Тема:** Бессерверный ИИ в Kubernetes

**Задача.** Serverless-платформы (в т.ч. на Kubernetes) платят «холодным
стартом»: при вызове функции после простоя execution environment нужно
пересоздавать, latency растёт. Стандартный фикс — держать idle-окружения
живыми фиксированное окно (keep-alive), но единое значение плохо подходит
к меняющейся нагрузке: слишком большое — тратит idle-ёмкость, слишком
маленькое — не спасает от cold start.

**Метод.** Авторы предлагают трактовать keep-alive time как **online control
parameter** — адаптивно подстраивать его в зависимости от наблюдаемой
нагрузки, а не задавать статически.

**Результаты.** Адаптивное управление keep-alive снижает cold-start latency
без пропорционального роста idle-ресурсов (по сравнению с фиксированным
окном).

**Ограничения.** Оценка на конкретном workload; не рассматриваются
multi-tenant сценарии с жёсткими SLO.

**Связь с проектом.** Наш HPA (min 3 реплики) — это «always-on» подход,
противоположный scale-to-zero. Статья показывает, что serverless AI в K8s
требует компромисса между latency (cold start) и стоимостью (idle keep-alive).
Для mock-sentiment это не критично (модель лёгкая), но при замене на
реальную LLM (vLLM) cold start станет узким местом.

---

### Статья 2: C-PCP: Correlation-Aware Proportional Critical Path Scheduling for Input-Sensitive Serverless Workflows
**arXiv:** 2612.34132 [cs.DC, cs.LG], 21 December 2026
**Авторы:** G Vasantha Reddy, Chandrashekhar Dharmarajan, Suvarthi Sarkar, Aryabartta Sahu
**Тема:** Бессерверный ИИ в Kubernetes / планирование

**Задача.** Serverless-платформы должны выделять ресурсы под SLO, минимизируя
стоимость. В реальных workflow время выполнения зависит от размера входа
(input-sensitive), а большинство подходов предполагают фиксированное время.

**Метод.** Correlation-Aware Proportional Critical Path Scheduling (C-PCP) —
планировщик, учитывающий корреляцию между этапами workflow и
input-sensitive характер времени выполнения; выделяет ресурсы пропорционально
критическому пути.

**Результаты.** C-PCP улучшает соблюдение SLO и снижает стоимость по
сравнению с baseline-планировщиками на input-sensitive serverless workflow.

**Ограничения.** Требует модели корреляции между этапами; оценка на
синтетических/реальных workflow, не на всех типах serverless-платформ.

**Связь с проектом.** Наш HPA масштабирует по CPU (single-metric, reactive).
C-PCP показывает, что для workflow-нагрузок нужен **проактивный** планировщик,
учитывающий структуру задачи и вход. Это следующий шаг эволюции после HPA.

---

### Статья 3: SandWeaver: A Workload-aware Sandbox Service for Post-training Coding Agents
**arXiv:** 2612.11230 [cs.DC], 7 December 2026
**Авторы:** Xiaozhe Yao, Saurav Banka, Richard Windsheim, Cedric Renggli, Shivaram Venkataraman, Ana Klimovic
**Тема:** ИИ-оптимизация распределения ресурсов / контейнеризация

**Задача.** Post-training coding-агентов (RL/RLHF) требует множества
изолированных sandbox-окружений (контейнеров) для выполнения кода.
Стандартные подходы (Docker-in-Docker, отдельный pod на задачу) создают
большой overhead по ресурсам и времени.

**Метод.** SandWeaver — workload-aware sandbox-сервис: переиспользует
sandbox-окружения между задачами, учитывает профиль нагрузки (workload-aware)
и оптимизирует распределение ресурсов.

**Результаты.** Снижение overhead по сравнению с наивными подходами
(контейнер на задачу); повышение утилизации ресурсов при post-training
coding-агентов.

**Ограничения.** Специализирован под coding-агентов; не оценивается на
общих ML-workload.

**Связь с проектом.** Наш Docker-образ 94 МБ (jlink) и Deployment с 3
репликами — это базовый уровень контейнеризации. SandWeaver показывает,
что для AI-workload (особенно RL-агентов) важна **workload-aware**
оркестрация sandbox'ов, а не просто «контейнер на задачу». Это направление
развития для нашего приложения при переходе от mock-sentiment к реальной
модели.

---

### Статья 4: CSBench: Evaluating Project-Level System Construction in Computer Science
**arXiv:** 2611.39717 [cs.AI, cs.SE], 29 November 2026
**Авторы:** Hongli Yu, Huang-ang Gao, Botian Wang, Hanlin Wu, YiFei Wang, Daoguang Zan, Anni Huang, Weinan Dai, Qijing Yu, Jiaze Chen, Wei-Ying Ma, Ya-Qin Zhang, Jingjing Liu, Mingxuan Wang, Hao Zhou
**Тема:** Контейнеризация ML / оценка LLM

**Задача.** Оценить, насколько LLM способны решать задачи уровня проекта
(не только отдельные функции), в т.ч. в контейнеризованных средах.

**Метод.** CSBench — бенчмарк из 100 экспертно отобранных задач по
компьютерным наукам (ОС, компиляторы, БД и т.д.), выполняемых в
**контейнеризованных средах**. Оценка 9 SOTA-LLM.

**Результаты.** Даже сильнейшая модель (GPT-5.2) достигает 94.44% на
подмножестве задач, но есть заметный разрыв по уровню проекта в целом.
Контейнеризация обеспечивает воспроизводимость оценки.

**Ограничения.** Оценка только LLM; не рассматриваются classical-подходы;
контейнеры используются как среда выполнения, а не как объект оптимизации.

**Связь с проектом.** CSBench подтверждает, что **контейнеризация — основа
воспроизводимости** при оценке AI-систем. Наш проект (Docker + Kubernetes +
ServiceMonitor) следует той же логике: контейнер фиксирует окружение,
Kubernetes — масштабирование, Prometheus — наблюдаемость.

---

### Статья 5: MaaT: Conformal Regime Adaptation for Learning-Based Network Systems
**arXiv:** 2612.46494 [cs.NI], 29 December 2026
**Авторы:** Claudio Fiandrino, Abhishek Duttagupta, Pablo Fernández Pérez, Iñaki Bravo, MohammadErfan Jabbari, Leonardo Bonati, Salvatore D'Oro, Michele Polese, Joerg Widmer, Tommaso Melodia
**Тема:** ИИ-оптимизация ресурсов / адаптация learning-based систем

**Задача.** Learning-based системы (в т.ч. RL для сетей и оркестрации) плохо
работают при смене режима (regime shift) — например, при изменении профиля
нагрузки. Нужна адаптация без переобучения с нуля.

**Метод.** MaaT — conformal regime adaptation: использует conformal prediction
для обнаружения смены режима и адаптации политики.

**Результаты.** MaaT повышает устойчивость learning-based систем к regime
shift по сравнению с фиксированной политикой; применимо к сетевым и
оркестрационным задачам.

**Ограничения.** Оценка на сетевых сценариях; перенос на Kubernetes-планировщики
требует адаптации.

**Связь с проектом.** Наш HPA — фиксированная политика (CPU 50%). MaaT
показывает, что learning-based оркестраторы (RL-планировщики) нуждаются
в механизме адаптации при смене профиля нагрузки — иначе RL-агент,
обученный на одном workload, деградирует на другом. Это ограничение
AGMARL-DKS-подобных подходов.

---

## 3. Синтез тенденций

### 3.1. ИИ-оптимизация распределения ресурсов

Статьи 3 (SandWeaver) и 5 (MaaT) показывают два аспекта:
- **workload-aware оркестрация** (SandWeaver): переиспользование sandbox'ов
  и учёт профиля нагрузки вместо «контейнер на задачу»;
- **адаптация learning-based политик** (MaaT): RL-агенты должны
  подстраиваться под смену режима, иначе деградируют.

Статья 4 (CSBench) добавляет третий аспект: **контейнеризация как основа
воспроизводимости** при оценке AI-систем. Вместе это формирует тенденцию:
от статических эвристик (как наш HPA по CPU) → к адаптивным
workload-aware политикам, работающим в контейнеризованной среде.

### 3.2. Бессерверный ИИ в Kubernetes

Статьи 1 (Adaptive Warm-State Retention) и 2 (C-PCP) показывают ключевой
компромисс serverless AI в K8s:
- **cold start vs idle cost**: keep-alive можно адаптивно подстраивать
  (статья 1), но единого значения для всех workload нет;
- **input-sensitive scheduling**: время выполнения зависит от входа,
  поэтому планировщик должен учитывать корреляцию этапов (статья 2).

Наш HPA (min 3 реплики, always-on) — противоположный полюс: нет cold start,
но есть постоянная стоимость idle-реплик. Для mock-sentiment это приемлемо;
для реальной LLM (vLLM) выбор между always-on и scale-to-zero станет
ключевым архитектурным решением.

### 3.3. RL для планирования задач

Статьи 3 (SandWeaver) и 5 (MaaT) показывают, что RL-подходы к планированию
и оркестрации требуют:
- **workload-aware** представления состояния (SandWeaver);
- **адаптации к regime shift** (MaaT) — иначе политика, обученная на одном
  профиле нагрузки, деградирует на другом.

Наш HPA — baseline: reactive, single-metric (CPU), без памяти о прошлых
инцидентах. RL-планировщики (AGMARL-DKS-подобные) — следующий шаг, но
с оговоркой: нужен механизм адаптации (MaaT) и workload-aware оркестрация
(SandWeaver).

---

## 4. Связь с проектом

- **HPA (CPU 50%, min 3, max 10)** — базовый reactive-autoscaler. Статьи 2
  (C-PCP) и 5 (MaaT) показывают, что для workflow-нагрузок и learning-based
  политик нужен проактивный и адаптивный подход. Наш HPA — корректный
  baseline, но не предел.
- **ServiceMonitor + Prometheus + Grafana** — основа телеметрии, которую
  используют RL-агенты (метрики CPU, memory, restarts, HTTP rate). Наш
  дашборд Grafana (12900 + «My») — прообраз observability-слоя для
  будущего RL-контроллера.
- **Mock-sentiment** можно заменить на реальную модель (vLLM) и добавить
  Knative scale-to-zero — но с оглядкой на cold start (статья 1) и
  input-sensitive scheduling (статья 2).
- **Docker-образ 94 МБ (jlink)** — хороший показатель на фоне среднего
  10.27 ГБ у ML-проектов (ML in a Box). Подход применим и к Python-ML
  (multi-stage + slim-base).
- **Контейнеризация как воспроизводимость** (CSBench, статья 4) — наш
  проект следует этой логике: Dockerfile фиксирует окружение, Kubernetes
  масштабирует, Prometheus наблюдает.

---

## 5. Список литературы

1. Pandey S.R., Küpper A. *Adaptive Warm-State Retention for Serverless
   Cold-Start Mitigation: Treating Keep-Alive Time as an Online Control
   Parameter.* arXiv:2611.28306 [cs.DC], 2026.
   https://arxiv.org/abs/2611.28306
2. Reddy G.V., Dharmarajan C., Sarkar S., Sahu A. *C-PCP: Correlation-Aware
   Proportional Critical Path Scheduling for Input-Sensitive Serverless
   Workflows.* arXiv:2612.34132 [cs.DC, cs.LG], 2026.
   https://arxiv.org/abs/2612.34132
3. Yao X., Banka S., Windsheim R., Renggli C., Venkataraman S., Klimovic A.
   *SandWeaver: A Workload-aware Sandbox Service for Post-training Coding
   Agents.* arXiv:2612.11230 [cs.DC], 2026.
   https://arxiv.org/abs/2612.11230
4. Yu H., Gao H., Wang B. et al. *CSBench: Evaluating Project-Level System
   Construction in Computer Science.* arXiv:2611.39717 [cs.AI, cs.SE], 2026.
   https://arxiv.org/abs/2611.39717
5. Fiandrino C., Duttagupta A., Fernández Pérez P. et al. *MaaT: Conformal
   Regime Adaptation for Learning-Based Network Systems.* arXiv:2612.46494
   [cs.NI], 2026.
   https://arxiv.org/abs/2612.46494