# AI-Powered DSA Visualizer

**An AI-assisted learning platform for data structures, algorithms, and coding problems.**

![Status](https://img.shields.io/badge/status-in%20development-blue) ![Java](https://img.shields.io/badge/Java-21-orange) ![Spring Boot](https://img.shields.io/badge/Spring%20Boot-backend-6DB33F) ![PostgreSQL](https://img.shields.io/badge/PostgreSQL-database-4169E1) ![TypeScript](https://img.shields.io/badge/TypeScript-AI%20service-3178C6)

## Overview

DSA Visualizer aims to make algorithms easier to understand by combining explanations, pseudocode, source code, complexity analysis, and visualizations in one learning experience.

The project separates responsibilities across a Java/Spring Boot application, a TypeScript/Node.js AI service, and a React frontend. PostgreSQL stores user and learning data as well as reusable algorithm artifacts.

This project is currently under active development, with ongoing work on AI service integration and interactive visualizations.

## Tech stack

| Layer | Technologies |
| --- | --- |
| Frontend (planned) | React, TypeScript, Vite |
| Core backend | Java 21, Spring Boot, Spring MVC, Spring Security, Spring Data JPA, JWT |
| AI backend | Node.js, TypeScript, Express, Zod; configurable OpenAI or Gemini provider |
| Database | PostgreSQL, including `JSONB` for flexible visualization specifications |
| Development | Maven, npm, Git, GitHub |

## Reusable artifact design

The `algorithm_artifacts` table includes a unique `cache_key`, generated content fields, a generation status, model/prompt metadata, and a `visualization_spec` column of type `JSONB`.

- **Cache key:** intended to identify reusable outputs across users, avoiding repeated model calls.
- **JSONB:** supports varying visualization payloads without requiring a separate relational schema for every algorithm type.
- **Learning history:** stored separately from reusable artifacts so user activity is not mixed with the global content cache.


## Core features

- **Authentication:** User registration, login, JWT-based authentication and Spring Security.
- **Algorithm and problem management:** REST APIs backed by a layered service and repository architecture.
- **AI content generation:** Configurable OpenAI and Gemini providers for explanations, pseudocode, source code, complexity analysis and visualization scripts.
- **Reusable artifacts:** Persistent artifact storage, unique SHA-256 cache keys and cache lookup by generation status.
- **Flexible visualization storage:** PostgreSQL JSONB for algorithm-specific visualization payloads.
- **Learning history:** User-specific learning records linked to reusable artifacts.
- **Subscription and payment records:** Backend models and APIs for plans, subscriptions and payment management.

## Repository structure

```text
DSA-VISUALIZER/
├── backend-spring/      # Spring Boot API, security, services, JPA models
├── backend-node/        # Express/TypeScript AI-generation service
├── frontend/            # React/Vite frontend scaffold
├── database/
│   ├── schema.sql       # PostgreSQL schema
│   └── seed/            # Seed SQL files
├── docs/                # API and architecture documentation
└── README.md
```
