# ADR-0005: Kubernetes deferred, with triggers to revisit

- **Status:** Accepted
- **Date:** 2026-11-16
- **Story:** PT-E01-S44 (SCRUM-257)

## Context

The system is one deployable (ADR-0001) run as one container image. The likely
hosted target is AWS App Runner, which runs a container with managed scaling,
TLS and deployments and needs no cluster administration. Operations are done
by one developer.

Kubernetes is a common default for container hosting, but it brings cluster
management, networking, ingress, secrets, upgrades, monitoring and cost.
Those pay off when running many independently deployed services or when
there are platform needs a simpler service cannot meet.

## Decision

We will **not adopt Kubernetes now**.

- Local environments use Docker Compose (ADR-0004).
- Hosted E1 targets AWS App Runner with infrastructure defined as code
  (Terraform or OpenTofu).
- The application stays Kubernetes-compatible by default: it is packaged as a
  container, configured by environment variables, logs to stdout as structured
  JSON, exposes `/health` and `/ready`, and holds no state on local disk. A
  later move to a cluster is a deployment change, not an application change.

**Triggers to revisit this decision** (any one is enough to start a review):
1. **Several independently deployed services** exist, for example a module
   extracted per ADR-0001, so that coordinating their deployment, networking
   and scaling becomes real work.
2. **Platform needs** App Runner cannot meet: sidecars, custom networking or
   service-to-service policies, jobs and workers with different scaling,
   fine-grained rollout strategies, or required private networking features.
   Heavy future features from the requirements (video streaming or calling,
   AI workloads, live classes) are the most likely cause.
3. **Multi-region** operation (roadmap phase 3) where the managed service's
   regional support or controls are not enough.
4. **Cost or limits**: App Runner pricing or quotas become a worse fit than
   running a cluster.
5. **Team growth** to the point where platform work has an owner.

## Alternatives considered

| Option | Why it was not chosen |
| --- | --- |
| Kubernetes (EKS or self-managed) now | High operational load for a single container. Time better spent on product. |
| AWS ECS on Fargate | A reasonable middle path, but more setup than App Runner for the same single-service need. It is the likely next step if App Runner is outgrown. |
| A single VM with Docker Compose | Cheapest, but manual patching, scaling and TLS, and weaker rollback and availability. |
| Serverless functions | Poor fit for the Vert.x model (see ADR-0001). |

## Consequences

**Positive**
- Minimal operations. Deploys are an image tag plus variables.
- Cost stays proportional to a single small service.
- No lock-in beyond the container image and environment variables.

**Negative / trade-offs**
- App Runner limits flexibility (networking, sidecars, scheduled workers). Some background jobs may need another AWS service.
- Learning Kubernetes later will be a project of its own, and it is not practised on this project in the meantime.
- Platform features (service mesh, advanced autoscaling) are not available until the triggers are met.

**Revisit when**
- Any of the triggers above occurs. Record the outcome in a new ADR that supersedes this one.

## Related

- ADR-0001 (single deployable), ADR-0004 (environments and E1).
- PT-E01-S14 (AWS and infrastructure as code).
