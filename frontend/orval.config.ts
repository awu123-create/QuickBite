import {
  defineConfig,
  defineTransformer,
  isVerb,
  type OpenApiOperationObject,
  type OpenApiPathItemObject,
  type OpenApiReferenceObject,
  type OpenApiResponseObject,
} from 'orval'

function isEventStreamOnlyOperation(operation: OpenApiOperationObject): boolean {
  const responses = Object.entries(operation.responses ?? {}) as Array<
    [string, OpenApiResponseObject | OpenApiReferenceObject | undefined]
  >
  const contentTypes = responses
    .filter(([status]) => /^2\d\d$/.test(status))
    .flatMap(([, response]) => {
      if (!response || '$ref' in response) return []
      return Object.keys(response.content ?? {})
    })

  return contentTypes.length > 0 && contentTypes.every((type) => type === 'text/event-stream')
}

const excludeEventStreamOperations = defineTransformer((document) => {
  const paths: NonNullable<typeof document.paths> = {}

  for (const [path, pathItem] of Object.entries(document.paths ?? {})) {
    if (!pathItem || path.endsWith('/event')) continue

    const filteredEntries = Object.entries(pathItem).filter(([method, operation]) => {
      if (!isVerb(method) || !operation) return true
      return !isEventStreamOnlyOperation(operation as OpenApiOperationObject)
    })
    const filteredPath = Object.fromEntries(filteredEntries) as OpenApiPathItemObject

    if (filteredEntries.some(([method, operation]) => isVerb(method) && operation)) {
      paths[path] = filteredPath
    }
  }

  return {
    ...document,
    paths,
  }
})

const input = {
  target: '../api/openapi/openapi.yaml',
  override: {
    transformer: excludeEventStreamOperations,
  },
}

export default defineConfig({
  quickbiteApi: {
    input,
    output: {
      client: 'fetch',
      httpClient: 'fetch',
      mode: 'tags-split',
      clean: true,
      target: './src/shared/api/generated/endpoints',
      schemas: './src/shared/api/generated/models',
      override: {
        fetch: {
          includeHttpResponseReturnType: false,
        },
        mutator: {
          path: './src/shared/api/request.ts',
          name: 'apiRequest',
        },
      },
    },
  },
  quickbiteZod: {
    input,
    output: {
      client: 'zod',
      mode: 'tags-split',
      clean: true,
      target: './src/shared/api/generated/zod',
      fileExtension: '.zod.ts',
      override: {
        zod: {
          generate: {
            param: true,
            query: true,
            header: false,
            body: true,
            response: false,
          },
        },
      },
    },
  },
})
